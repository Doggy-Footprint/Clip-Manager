package com.doggy.clip_manager.core.operation

import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo
import android.app.Application
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationManager
import android.content.pm.ServiceInfo
import android.os.Process
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.TransferProgress
import com.doggy.clip_manager.core.testing.util.awaitRunningMain
import dagger.hilt.internal.GeneratedComponent
import dagger.hilt.internal.GeneratedComponentManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config

internal class TransferTestApplication : Application(), GeneratedComponentManager<TransferServiceEntryPoint> {
    val watch = TransferWatch {}

    override fun generatedComponent(): TransferServiceEntryPoint = object : TransferServiceEntryPoint, GeneratedComponent {
        override fun watch() = watch
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = TransferTestApplication::class)
class TransferServiceTest {
    private val application = ApplicationProvider.getApplicationContext<TransferTestApplication>()
    private val watch get() = application.watch
    private val scope = CoroutineScope(Dispatchers.Main)
    private var cancels = 0
    private val work = Work(scope, watch) { cancels++ }
    private val running = TransferStatus.Running(
        TransferKind.COPY,
        TransferProgress(bytesDone = 30, bytesTotal = 100, filesTotal = 2, currentName = "trip.mp4"),
        TransferPace(bytesPerSecond = 1, secondsLeft = 70),
    )
    private lateinit var service: ServiceController<TransferService>

    @Before
    fun startAWatchedTransfer() {
        watch.begin(work, running)
        service = Robolectric.buildService(TransferService::class.java).create().startCommand(0, 1)
    }

    @After
    fun endTheWork() = scope.cancel()

    private val shadow get() = shadowOf(service.get())
    private val notifications get() = shadowOf(application.getSystemService(NotificationManager::class.java))

    private fun Notification.text(key: String) = extras.getCharSequence(key)?.toString()

    private fun ongoing(): Notification = notifications.getNotification(TransferService.ONGOING_ID)

    private fun result(): Notification? = notifications.getNotification(TransferService.RESULT_ID)

    private fun putTheAppOutOfSight() = setImportance(RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE)

    private fun setImportance(level: Int) {
        val process = RunningAppProcessInfo().apply {
            pid = Process.myPid()
            importance = level
        }
        shadowOf(application.getSystemService(ActivityManager::class.java)).setProcesses(listOf(process))
    }

    @Test
    fun aRunningTransfer_keepsTheServiceInTheForeground_andShowsHowFarItIs() {
        assertEquals("복사 중", ongoing().text(Notification.EXTRA_TITLE))
        assertEquals("trip.mp4", ongoing().text(Notification.EXTRA_TEXT))
        assertEquals("30% · 2분 남음", ongoing().text(Notification.EXTRA_SUB_TEXT))
        assertEquals(30, ongoing().extras.getInt(Notification.EXTRA_PROGRESS))
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC, service.get().foregroundServiceType)
        assertFalse(shadow.isStoppedBySelf)
    }

    @Test
    fun cancelInTheNotification_cancelsTheTransfer() {
        val cancel = shadowOf(ongoing().actions.single().actionIntent).savedIntent

        service.withIntent(cancel).startCommand(0, 2)

        assertEquals(1, cancels)
    }

    @Test
    fun aTransferThatCannotStopHalfway_hasNoCancel() {
        watch.update(work, running.copy(kind = TransferKind.RESTORE))

        awaitRunningMain(TIMEOUT_MS) { ongoing().text(Notification.EXTRA_TITLE) == "복원 중" }
        assertEquals(0, ongoing().actions.orEmpty().size)
    }

    @Test
    fun aTransferThatNeedsAnAnswer_saysSo_andKeepsTheServiceAlive() {
        watch.update(work, TransferStatus.NeedsAnswer(TransferKind.COPY))

        awaitRunningMain(TIMEOUT_MS) { ongoing().text(Notification.EXTRA_TITLE) == "확인이 필요합니다" }
        assertEquals(0, ongoing().actions.orEmpty().size)
        assertFalse(shadow.isStoppedBySelf)
    }

    @Test
    fun theEnd_outOfSight_leavesTheFinalMessageAndStopsTheService() {
        putTheAppOutOfSight()

        watch.finish(work, TransferStatus.Ended(TransferKind.COPY, "실패 1건: 저장 공간이 부족합니다"))

        awaitRunningMain(TIMEOUT_MS) { shadow.isStoppedBySelf }
        assertEquals("실패 1건: 저장 공간이 부족합니다", result()?.text(Notification.EXTRA_TEXT))
        assertTrue(shadow.isForegroundStopped)
    }

    @Test
    fun theEnd_whileTheAppIsOnScreen_leavesNoNotification() {
        setImportance(RunningAppProcessInfo.IMPORTANCE_FOREGROUND)

        watch.finish(work, TransferStatus.Ended(TransferKind.COPY, "1개를 복사했습니다"))

        awaitRunningMain(TIMEOUT_MS) { shadow.isStoppedBySelf }
        assertNull(result())
    }

    @Test
    fun aTransferWhoseScreenIsGone_stopsTheServiceSilently() {
        putTheAppOutOfSight()

        watch.finish(work, null)

        awaitRunningMain(TIMEOUT_MS) { shadow.isStoppedBySelf }
        assertNull(result())
    }

    @Test
    fun aServiceThatStartsAfterItsTransferEnded_stopsAtOnce() {
        watch.finish(work, null)

        val late = Robolectric.buildService(TransferService::class.java).create().startCommand(0, 1)

        awaitRunningMain(TIMEOUT_MS) { shadowOf(late.get()).isStoppedBySelf }
    }

    @Test
    fun whenTheSystemRefusesTheForeground_theTransferGoesOnWithoutTheService() {
        val refused = Robolectric.buildService(TransferService::class.java).create()
        shadowOf(refused.get()).setThrowInStartForeground(ForegroundServiceStartNotAllowedException("Time limit already exhausted"))

        refused.startCommand(0, 1)

        assertTrue(shadowOf(refused.get()).isStoppedBySelf)
        assertEquals(running, watch.status.value)
        assertEquals(0, cancels)
    }

    @Test
    fun whenTheSystemsTimeLimitRunsOut_theServiceStopsAndTheTransferGoesOn() {
        service.get().onTimeout(1, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)

        assertTrue(shadow.isStoppedBySelf)
        assertTrue(shadow.isForegroundStopped)
        assertEquals(running, watch.status.value)
        assertEquals(0, cancels)
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
