package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaMetadataRepository
import com.doggy.clip_manager.core.testing.repository.TestRecentPlaybackRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi", shadows = [ShadowTrackPlayer::class])
class PlayerCloseTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val playerViewModel = PlayerViewModel(TestRecentPlaybackRepository(), PlaybackSpeedSession())
    private val metadataViewModel = MediaMetadataViewModel(TestMediaIdentityRepository(), TestMediaMetadataRepository())
    private var path by mutableStateOf<String?>(null)
    private var fullscreen by mutableStateOf(false)

    @Before
    fun resetNativePlayer() = ShadowTrackPlayer.reset()

    private fun showPlaying() {
        path = temp.newFile("clip.mp4").path
        rule.setContent {
            ClipTheme(dynamicColor = false) {
                PlayerPane(
                    path = path,
                    isFullscreen = fullscreen,
                    onToggleFullscreen = { fullscreen = !fullscreen },
                    onClose = { path = null },
                    viewModel = playerViewModel,
                    metadataViewModel = metadataViewModel,
                )
            }
        }
        rule.waitRunningMain(5_000) { ShadowTrackPlayer.playing }
    }

    private fun pressBack() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    @Test
    fun back_closesTheVideo() {
        showPlaying()

        pressBack()

        assertEquals(null, path)
        rule.onNodeWithText(EMPTY_TITLE).assertExists()
    }

    @Test
    fun backInFullscreen_leavesFullscreenAndKeepsTheVideo_thenTheNextBackClosesIt() {
        fullscreen = true
        showPlaying()

        pressBack()

        assertFalse(fullscreen)
        assertNotNull(path)

        pressBack()

        assertEquals(null, path)
    }

    @Test
    fun backArrow_closesTheVideo() {
        showPlaying()

        rule.onNode(desc(Desc.CLOSE)).performClick()

        assertEquals(null, path)
    }

    @Test
    fun reopeningTheSameVideoAfterItsSlotWasCleared_playsItAgain() {
        showPlaying()
        val clip = path

        path = null
        rule.waitForIdle()
        assertFalse(ShadowTrackPlayer.playing)

        path = clip
        rule.waitForIdle()
        rule.waitRunningMain(5_000) { ShadowTrackPlayer.playing }
    }

    private companion object {
        const val EMPTY_TITLE = "재생할 동영상을 선택하세요"
    }
}
