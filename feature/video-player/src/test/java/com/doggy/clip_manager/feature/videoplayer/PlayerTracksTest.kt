package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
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
import com.doggy.clip_manager.core.ui.ViewerFileActions
import java.io.File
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
class PlayerTracksTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val playerViewModel = PlayerViewModel(TestRecentPlaybackRepository(), PlaybackSpeedSession())
    private val metadataViewModel = MediaMetadataViewModel(TestMediaIdentityRepository(), TestMediaMetadataRepository())

    @Before
    fun resetNativePlayer() = ShadowTrackPlayer.reset()

    private fun choice(label: String): SemanticsMatcher = hasText(label) and isSelectable()

    private fun video(withSrt: Boolean = false): File {
        val video = temp.newFile("two_audio_subs.mkv")
        if (withSrt) {
            File(temp.root, "two_audio_subs.srt").writeText("1\n00:00:00,500 --> 00:00:03,000\n외부 자막 줄\n")
        }
        return video
    }

    private fun show(video: File, fileActions: ViewerFileActions? = null) {
        rule.setContent {
            ClipTheme(dynamicColor = false) {
                PlayerPane(
                    path = video.path,
                    isFullscreen = false,
                    onToggleFullscreen = {},
                    fileActions = fileActions,
                    viewModel = playerViewModel,
                    metadataViewModel = metadataViewModel,
                )
            }
        }
    }

    private fun awaitText(text: String) {
        rule.waitRunningMain(5_000) { rule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun pick(label: String) {
        rule.onNode(desc(Desc.MORE)).performClick()
        rule.waitForIdle()
        rule.onNode(choice(label)).performScrollTo().performClick()
        rule.waitForIdle()
    }

    @Test
    fun choosingKorean_switchesTheNativeAudioTrack() {
        show(video())

        pick("한국어")

        assertEquals(listOf(2), ShadowTrackPlayer.selectedAudio)
        rule.onNode(desc(Desc.MORE)).performClick()
        rule.waitForIdle()
        rule.onNode(choice("한국어")).assertIsSelected()
    }

    @Test
    fun embeddedSubtitle_showsByDefault_andOffHidesIt() {
        show(video())

        awaitText("내장 자막 3")
        pick("끄기")

        rule.waitRunningMain(5_000) { rule.onAllNodesWithText("내장 자막 3", useUnmergedTree = true).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun sidecarSrt_winsOverEmbedded_andAnEmbeddedTrackCanReplaceIt() {
        show(video(withSrt = true))

        awaitText("외부 자막 줄")
        pick("트랙 1")

        awaitText("내장 자막 3")
        rule.onNodeWithText("외부 자막 줄", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun languageSidecars_showTheDeviceLanguageFirst_andTheOthersCanBePicked() {
        val video = video()
        File(temp.root, "two_audio_subs.ko.srt").writeText("1\n00:00:00,500 --> 00:00:03,000\n한국어 줄\n")
        File(temp.root, "two_audio_subs.en.srt").writeText("1\n00:00:00,500 --> 00:00:03,000\nEnglish line\n")
        show(video)

        awaitText("English line")
        pick("two_audio_subs.ko.srt")

        awaitText("한국어 줄")
        rule.onNodeWithText("English line", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun delete_pausesPlaybackAndHandsTheFileToTheHost() {
        var deletes = 0
        show(video(), ViewerFileActions(onShare = {}, onOpenWith = {}, onDelete = { deletes++ }))
        rule.waitRunningMain(5_000) { ShadowTrackPlayer.playing }

        rule.onNode(desc(Desc.MORE)).performClick()
        rule.waitForIdle()
        rule.onNodeWithText("삭제").performClick()
        rule.waitForIdle()

        assertEquals(1, deletes)
        assertTrue("playback must pause on delete", !ShadowTrackPlayer.playing)
    }
}
