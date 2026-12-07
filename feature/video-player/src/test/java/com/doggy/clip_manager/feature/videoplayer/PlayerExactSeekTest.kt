package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaMetadataRepository
import com.doggy.clip_manager.core.testing.repository.TestRecentPlaybackRepository
import com.doggy.clip_manager.feature.videoplayer.engine.SeekMode
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi", shadows = [ShadowTrackPlayer::class])
class PlayerExactSeekTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val playerViewModel = PlayerViewModel(TestRecentPlaybackRepository(), PlaybackSpeedSession())
    private val metadataViewModel = MediaMetadataViewModel(TestMediaIdentityRepository(), TestMediaMetadataRepository())
    private val seekBar = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)

    @Before
    fun resetNativePlayer() = ShadowTrackPlayer.reset()

    private fun show() {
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
    }

    private fun lastSeek(): Pair<Long, Int> = ShadowTrackPlayer.seeks.last()

    @Test
    fun skipForward_seeksExactlyFiveSecondsAhead() {
        show()

        rule.onNode(desc(Desc.FORWARD)).performClick()

        assertEquals(6_000L to SeekMode.EXACT.nativeValue, lastSeek())
    }

    @Test
    fun tapOnTheSeekBar_seeksExactlyToTheTappedPosition() {
        show()

        rule.onNode(seekBar).performSemanticsAction(SemanticsActions.SetProgress) { it(3_000f) }

        assertEquals(3_000L to SeekMode.EXACT.nativeValue, lastSeek())
    }

    @Test
    fun releasingASeekBarDragPastTheEnd_seeksExactlyToTheEnd() {
        show()

        rule.onNode(seekBar).performTouchInput { swipe(center, Offset(right + width, centerY), durationMillis = 1_000) }

        assertEquals(7_000L to SeekMode.EXACT.nativeValue, lastSeek())
    }
}
