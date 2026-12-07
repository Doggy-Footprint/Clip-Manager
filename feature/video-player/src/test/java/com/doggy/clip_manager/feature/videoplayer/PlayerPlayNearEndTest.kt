package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaMetadataRepository
import com.doggy.clip_manager.core.testing.repository.TestRecentPlaybackRepository
import com.doggy.clip_manager.feature.videoplayer.engine.SeekMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi", shadows = [ShadowTrackPlayer::class])
class PlayerPlayNearEndTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val playerViewModel = PlayerViewModel(TestRecentPlaybackRepository(), PlaybackSpeedSession())
    private val metadataViewModel = MediaMetadataViewModel(TestMediaIdentityRepository(), TestMediaMetadataRepository())
    private val seekBar = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)

    @Before
    fun resetNativePlayer() = ShadowTrackPlayer.reset()

    private fun showPlaying() {
        val video = temp.newFile("clip.mp4")
        rule.setContent {
            ClipTheme(dynamicColor = false) {
                PlayerPane(
                    path = video.path,
                    isFullscreen = false,
                    onToggleFullscreen = {},
                    viewModel = playerViewModel,
                    metadataViewModel = metadataViewModel,
                )
            }
        }
        rule.onNode(seekBar).assertIsEnabled()
        rule.waitRunningMain(5_000) { ShadowTrackPlayer.playing }
    }

    @Test
    fun playAfterDroppingThePausedSeekBarIntoTheLastSecond_resumesFromTheDrop() {
        showPlaying()
        rule.onNode(desc(Desc.PAUSE)).performClick()

        rule.onNode(seekBar).performSemanticsAction(SemanticsActions.SetProgress) { it(6_500f) }
        rule.onNode(desc(Desc.PLAY)).performClick()

        assertEquals(6_500L to SeekMode.EXACT.nativeValue, ShadowTrackPlayer.seeks.last())
        assertTrue(ShadowTrackPlayer.playing)
    }

    @Test
    fun playAfterTheVideoStoppedAtItsEnd_startsOver() {
        showPlaying()

        ShadowTrackPlayer.positionMs = 6_967
        ShadowTrackPlayer.ended = true
        rule.waitRunningMain(5_000) { !ShadowTrackPlayer.playing }
        rule.onNode(desc(Desc.PLAY)).performClick()

        assertEquals(0L to SeekMode.EXACT.nativeValue, ShadowTrackPlayer.seeks.last())
        assertTrue(ShadowTrackPlayer.playing)
    }

    @Test
    fun aVideoWhoseLastFrameIsFarFromTheEndOfItsSound_stopsWhenThePlayerSaysItEnded() {
        showPlaying()

        ShadowTrackPlayer.positionMs = 5_000
        ShadowTrackPlayer.ended = true

        rule.waitRunningMain(5_000) { !ShadowTrackPlayer.playing }
    }

    @Test
    fun aClipOfOneSecondOrLess_keepsPlayingAtZeroUntilThePlayerSaysItEnded() {
        ShadowTrackPlayer.durationMs = 800
        ShadowTrackPlayer.positionMs = 0
        showPlaying()

        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()

        assertTrue("an 800 ms clip stopped at 0 before it ended", ShadowTrackPlayer.playing)
        assertTrue(ShadowTrackPlayer.seeks.isEmpty())
    }

    @Test
    fun playAfterPausingAShortClipAtZero_resumesWithoutStartingOver() {
        ShadowTrackPlayer.durationMs = 800
        ShadowTrackPlayer.positionMs = 0
        showPlaying()
        rule.onNode(desc(Desc.PAUSE)).performClick()

        ShadowTrackPlayer.positionMs = 400
        rule.onNode(desc(Desc.PLAY)).performClick()

        assertTrue(ShadowTrackPlayer.seeks.isEmpty())
        assertTrue(ShadowTrackPlayer.playing)
    }
}
