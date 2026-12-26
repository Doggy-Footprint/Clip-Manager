package com.doggy.clip_manager.feature.videoplayer.export

import android.app.Application
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.testing.util.awaitRunningMain
import com.doggy.clip_manager.feature.videoplayer.FakeExporter
import dagger.hilt.internal.GeneratedComponent
import dagger.hilt.internal.GeneratedComponentManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config

private const val TIMEOUT_MS = 5_000L

internal class ExportTestApplication : Application(), GeneratedComponentManager<ExportServiceEntryPoint> {
    val exporter = FakeExporter()
    val jobs by lazy { ExportJobs(exporter, PendingFiles(this)) {} }

    override fun generatedComponent(): ExportServiceEntryPoint = object : ExportServiceEntryPoint, GeneratedComponent {
        override fun jobs() = jobs
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ExportTestApplication::class)
class ExportServiceTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val application = ApplicationProvider.getApplicationContext<ExportTestApplication>()
    private val jobs get() = application.jobs
    private lateinit var service: ServiceController<ExportService>

    @Before
    fun startAJobAndItsService() {
        application.exporter.write = FakeExporter::saveHalfUntilStopped
        jobs.start(ExportRequest(ExportFormat.GIF, listOf(temp.newFile("clip.mp4"))))
        service = Robolectric.buildService(ExportService::class.java).create().startCommand(0, 1)
    }

    @After
    fun stopTheWork() = jobs.cancel()

    private val shadow get() = shadowOf(service.get())

    private fun text(key: String) = shadow.lastForegroundNotification?.extras?.getCharSequence(key)?.toString()

    private fun shownProgress(): Int? = shadowOf(application.getSystemService(NotificationManager::class.java))
        .allNotifications.singleOrNull()?.extras?.getInt(Notification.EXTRA_PROGRESS)

    @Test
    fun aRunningExport_keepsTheServiceInTheForeground_andShowsItsProgress() {
        assertEquals("GIF 저장 중", text(Notification.EXTRA_TITLE))
        awaitRunningMain(TIMEOUT_MS) { shownProgress() == 50 }
        assertFalse(shadow.isStoppedBySelf)
    }

    @Test
    fun aRunningExport_tellsTheSystemThatItProcessesMedia() {
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING, service.get().foregroundServiceType)
    }

    @Test
    @Config(sdk = [34])
    fun aRunningExportBeforeAndroid15_tellsTheSystemThatItSyncsData() {
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC, service.get().foregroundServiceType)
    }

    @Test
    fun cancelInTheNotification_stopsTheExportAndTheService() {
        val cancel = shadowOf(shadow.lastForegroundNotification.actions.single().actionIntent).savedIntent

        service.withIntent(cancel).startCommand(0, 2)

        awaitRunningMain(TIMEOUT_MS) { shadow.isStoppedBySelf }
        assertTrue(jobs.summary.value?.cancelled == true)
        assertTrue(shadow.isForegroundStopped)
    }

    @Test
    fun aServiceThatStartsAfterItsJobEnded_stopsAtOnce() {
        jobs.cancel()
        awaitRunningMain(TIMEOUT_MS) { jobs.progress.value == null }

        val late = Robolectric.buildService(ExportService::class.java, Intent()).create().startCommand(0, 1)

        awaitRunningMain(TIMEOUT_MS) { shadowOf(late.get()).isStoppedBySelf }
    }

    @Test
    fun whenTheTimeLimitIsAlreadyUsedUp_theExportGoesOnWithoutTheService() {
        val refused = Robolectric.buildService(ExportService::class.java, Intent()).create()
        shadowOf(refused.get()).setThrowInStartForeground(ForegroundServiceStartNotAllowedException("Time limit already exhausted"))

        refused.startCommand(0, 1)

        assertTrue(shadowOf(refused.get()).isStoppedBySelf)
        awaitRunningMain(TIMEOUT_MS) { jobs.progress.value?.fraction == 0.5f }
        assertNull(jobs.summary.value)
    }

    @Test
    fun whenTheSystemsTimeLimitRunsOut_theExportIsCancelled() {
        service.get().onTimeout(1, 0)

        awaitRunningMain(TIMEOUT_MS) { jobs.summary.value?.cancelled == true }
        assertTrue(shadow.isStoppedBySelf)
        assertEquals(listOf("clip.mp4"), temp.root.list()?.toList())
    }
}
