package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaMetadataRepository
import com.doggy.clip_manager.core.testing.repository.TestRecentPlaybackRepository
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi", shadows = [ShadowTrackPlayer::class])
class PlayerLifecycleTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val playerViewModel = PlayerViewModel(TestRecentPlaybackRepository(), PlaybackSpeedSession())
    private val metadataViewModel = MediaMetadataViewModel(TestMediaIdentityRepository(), TestMediaMetadataRepository())

    @Before
    fun resetNativePlayer() = ShadowTrackPlayer.reset()

    @Test
    fun leavingTheApp_pausesTheVideo_andComingBackLeavesItPaused() {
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
        rule.waitRunningMain(5_000) { ShadowTrackPlayer.playing }

        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        assertFalse("the video kept playing after the app left the screen", ShadowTrackPlayer.playing)

        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle()
        assertFalse("the video started again by itself on return", ShadowTrackPlayer.playing)
    }
}
