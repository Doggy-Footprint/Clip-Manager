package com.doggy.clip_manager.feature.editor.engine

import android.app.ForegroundServiceStartNotAllowedException
import android.content.Context
import android.media.MediaFormat
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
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
import org.robolectric.annotation.Config

private const val JOB_TIMEOUT_MS = 30_000L

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [ShadowSampleExtractor::class, ShadowRecordingMuxer::class])
class EditServiceStartTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Before
    fun aOneSecondClip() {
        ShadowRecordingMuxer.clear()
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, 320, 180).apply { setLong(MediaFormat.KEY_DURATION, 1_000_000L) }
        ShadowSampleExtractor.tracks = listOf(FakeTrack(format, listOf(FakeSample(0L, "v0"), FakeSample(500_000L, "v500", sync = false))))
        EditJobs.setCurrent(null)
    }

    @After
    fun forgetTheJob() = EditJobs.setCurrent(null)

    private fun serviceFor(range: TimeRange) = Robolectric.buildService(
        EditService::class.java,
        EditService.encodeStartIntent(
            ApplicationProvider.getApplicationContext<Context>(),
            EditSpec(folder.newFile("clip.mp4").path, listOf(range), CutMode.FAST),
        ),
    ).create()

    @Test
    fun aCutOfNoLength_endsTheServiceAndNotTheApp() {
        val service = serviceFor(TimeRange(0L, 0L)).startCommand(0, 1).get()

        assertTrue(shadowOf(service).isForegroundStopped)
        assertTrue(shadowOf(service).isStoppedBySelf)
        assertNull(EditJobs.current.value)
    }

    @Test
    fun whenTheTimeLimitIsAlreadyUsedUp_theEditIsStillMade() {
        val service = serviceFor(TimeRange(0L, 1_000_000L))
        shadowOf(service.get()).setThrowInStartForeground(ForegroundServiceStartNotAllowedException("Time limit already exhausted"))

        service.startCommand(0, 1)

        val end = runBlocking {
            withTimeout(JOB_TIMEOUT_MS) { checkNotNull(EditJobs.current.value).state.first { it is EditState.Completed || it is EditState.Failed } }
        }
        assertEquals(EditState.Completed::class, end::class)
    }
}
