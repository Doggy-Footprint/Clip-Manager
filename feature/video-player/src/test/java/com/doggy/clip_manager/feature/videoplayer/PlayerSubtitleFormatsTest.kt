package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaMetadataRepository
import com.doggy.clip_manager.core.testing.repository.TestRecentPlaybackRepository
import java.io.File
import java.util.Locale
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi", shadows = [ShadowTrackPlayer::class])
class PlayerSubtitleFormatsTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val viewModel = PlayerViewModel(TestRecentPlaybackRepository(), PlaybackSpeedSession())
    private val metadataViewModel = MediaMetadataViewModel(TestMediaIdentityRepository(), TestMediaMetadataRepository())
    private val deviceLocale = Locale.getDefault()

    @Before
    fun onAKoreanDevice() {
        ShadowTrackPlayer.reset()
        Locale.setDefault(Locale.KOREA)
    }

    @After
    fun restoreLocale() = Locale.setDefault(deviceLocale)

    private fun show(video: File) {
        rule.setContent {
            ClipTheme(dynamicColor = false) {
                PlayerPane(
                    path = video.path,
                    isFullscreen = false,
                    onToggleFullscreen = {},
                    viewModel = viewModel,
                    metadataViewModel = metadataViewModel,
                )
            }
        }
    }

    private fun awaitText(text: String) {
        rule.waitRunningMain(5_000) { rule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun choice(label: String) = hasText(label) and isSelectable()

    @Test
    fun samiWithKoreanAndEnglish_showsKoreanFirst_andPickingEnglishShowsItsText() {
        ShadowTrackPlayer.positionMs = 2_000
        val video = temp.newFile("movie.mkv")
        File(temp.root, "movie.smi").writeBytes(koreanAndEnglishSami)

        show(video)
        awaitText("안녕하세요")
        rule.runOnIdle { viewModel.pause() }
        rule.onNode(desc(Desc.MORE)).performClick()
        rule.waitForIdle()
        rule.onNode(choice("movie.smi · 한국어")).performScrollTo().assertIsSelected()
        rule.onNode(choice("movie.smi · 영어")).performScrollTo().performClick()

        awaitText("Hello there")
        rule.onNodeWithText("안녕하세요", useUnmergedTree = true).assertDoesNotExist()
    }
}
