package com.doggy.clip_manager.feature.videoplayer

import com.doggy.clip_manager.core.testing.repository.TestRecentPlaybackRepository
import com.doggy.clip_manager.core.testing.util.awaitRunningMain
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [ShadowTrackPlayer::class])
class PlayerSubtitleSyncTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val viewModel = PlayerViewModel(TestRecentPlaybackRepository(), PlaybackSpeedSession())

    @Before
    fun resetNativePlayer() = ShadowTrackPlayer.reset()

    private fun video(name: String = "sync"): File = temp.newFile("$name.mkv")

    private fun openWithCues() {
        val video = video()
        File(temp.root, "sync.srt").writeText(
            "1\n00:00:00,000 --> 00:00:02,000\none\n\n2\n00:00:02,000 --> 00:00:04,000\ntwo\n",
        )
        viewModel.open(video.path)
        awaitRunningMain(5_000) { viewModel.subtitleChoice is SubtitleChoice.External }
    }

    @Test
    fun laterOffset_showsTheCueThatWasDueThatMuchEarlier() {
        openWithCues()

        assertEquals("two", viewModel.subtitleAt(2_500))
        viewModel.subtitleOffsetMs = 1_000
        assertEquals("one", viewModel.subtitleAt(2_500))
    }

    @Test
    fun earlierOffset_showsTheCueThatIsDueThatMuchLater() {
        openWithCues()

        assertEquals("one", viewModel.subtitleAt(1_500))
        viewModel.subtitleOffsetMs = -1_000
        assertEquals("two", viewModel.subtitleAt(1_500))
    }

    @Test
    fun embeddedTrack_followsTheOffsetToo() {
        viewModel.open(video().path)

        assertEquals(SubtitleChoice.Embedded(3), viewModel.subtitleChoice)
        assertNull(viewModel.subtitleAt(ShadowTrackPlayer.POSITION_MS + 500))
        viewModel.subtitleOffsetMs = 500
        assertEquals("내장 자막 3", viewModel.subtitleAt(ShadowTrackPlayer.POSITION_MS + 500))
    }

    @Test
    fun openingAnotherVideo_startsBackInSync() {
        viewModel.open(video("first").path)
        viewModel.subtitleOffsetMs = 1_000

        viewModel.open(video("second").path)

        assertEquals(0L, viewModel.subtitleOffsetMs)
    }
}
