package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaMetadataRepository
import com.doggy.clip_manager.core.testing.repository.TestRecentPlaybackRepository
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
class PlayerIdlePollTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val playerViewModel = PlayerViewModel(TestRecentPlaybackRepository(), PlaybackSpeedSession())
    private val metadataViewModel = MediaMetadataViewModel(TestMediaIdentityRepository(), TestMediaMetadataRepository())
    private var path by mutableStateOf<String?>(null)

    @Before
    fun resetNativePlayer() = ShadowTrackPlayer.reset()

    private fun showPlaying() {
        path = temp.newFile("clip.mp4").path
        rule.setContent {
            ClipTheme(dynamicColor = false) {
                PlayerPane(
                    path = path,
                    isFullscreen = false,
                    onToggleFullscreen = {},
                    onClose = { path = null },
                    viewModel = playerViewModel,
                    metadataViewModel = metadataViewModel,
                )
            }
        }
        rule.waitRunningMain(5_000) { ShadowTrackPlayer.playing }
    }

    private fun positionReadsOverTwoSeconds(): Int {
        rule.waitForIdle()
        ShadowTrackPlayer.positionReads = 0
        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()
        return ShadowTrackPlayer.positionReads
    }

    @Test
    fun whilePlaying_thePaneKeepsReadingThePosition() {
        showPlaying()

        assertTrue(positionReadsOverTwoSeconds() >= 5)
    }

    @Test
    fun whilePaused_thePaneStopsReadingThePosition() {
        showPlaying()
        rule.onNode(desc(Desc.PAUSE)).performClick()

        assertEquals(0, positionReadsOverTwoSeconds())
    }

    @Test
    fun afterTheEnd_thePaneStopsReadingThePosition() {
        showPlaying()
        ShadowTrackPlayer.ended = true
        rule.waitRunningMain(5_000) { !ShadowTrackPlayer.playing }

        assertEquals(0, positionReadsOverTwoSeconds())
    }

    @Test
    fun afterClosing_thePaneStopsReadingThePosition_andReleasesThePlayer() {
        showPlaying()
        rule.onNode(desc(Desc.CLOSE)).performClick()

        assertEquals(0, positionReadsOverTwoSeconds())
        assertTrue(ShadowTrackPlayer.released)
    }

    @Test
    fun skippingWhilePaused_showsTheSubtitleAtTheNewPosition() {
        ShadowTrackPlayer.positionMs = ShadowTrackPlayer.POSITION_MS + SKIP_MS
        showPlaying()
        rule.onNode(desc(Desc.PAUSE)).performClick()

        rule.onNode(desc(Desc.REWIND)).performClick()

        rule.waitRunningMain(5_000) { rule.onAllNodesWithText(SUBTITLE, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }

    private companion object {
        const val SKIP_MS = 5_000L
        const val SUBTITLE = "내장 자막 3"
    }
}
