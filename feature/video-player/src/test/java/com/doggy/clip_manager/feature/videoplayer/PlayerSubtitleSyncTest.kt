package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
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
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi", shadows = [ShadowTrackPlayer::class])
class PlayerSubtitleSyncTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val viewModel = PlayerViewModel(TestRecentPlaybackRepository(), PlaybackSpeedSession())
    private val metadataViewModel = MediaMetadataViewModel(TestMediaIdentityRepository(), TestMediaMetadataRepository())

    @Before
    fun resetNativePlayer() = ShadowTrackPlayer.reset()

    private fun video(name: String = "sync"): File = temp.newFile("$name.mkv")

    private fun videoWithCues(): File {
        val video = video()
        File(temp.root, "sync.srt").writeText(
            "1\n00:00:00,000 --> 00:00:02,000\none\n\n2\n00:00:02,000 --> 00:00:04,000\ntwo\n",
        )
        return video
    }

    private fun openWithCues() {
        viewModel.open(videoWithCues().path)
        awaitRunningMain(5_000) { viewModel.subtitleChoice is SubtitleChoice.External }
    }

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

    private fun openMenu() {
        rule.onNode(desc(Desc.MORE)).performClick()
        rule.waitForIdle()
    }

    private fun tap(description: String) {
        rule.onNode(desc(description)).performScrollTo().performClick()
        rule.waitForIdle()
    }

    private fun pick(label: String) {
        rule.onNode(hasText(label) and isSelectable()).performScrollTo().performClick()
        rule.waitForIdle()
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

    @Test
    fun tappingLaterThreeTimes_readsThreeTenthsLate_andResetReadsInSync() {
        show(videoWithCues())
        awaitText("one")
        openMenu()

        repeat(3) { tap(LATER) }
        rule.onNodeWithText("0.3초 늦게").assertExists()

        tap(RESET)
        rule.onNodeWithText("맞춤").assertExists()
        rule.onNode(desc(RESET)).assertDoesNotExist()
    }

    @Test
    fun offset_staysWhenAnotherSubtitleTrackIsPicked() {
        show(videoWithCues())
        awaitText("one")
        openMenu()

        repeat(2) { tap(EARLIER) }
        pick("트랙 1")

        rule.onNodeWithText("0.2초 빨리").assertExists()
    }

    @Test
    fun turningSubtitlesOff_removesTheSyncRow() {
        show(videoWithCues())
        awaitText("one")
        openMenu()
        rule.onNodeWithText("자막 싱크").assertExists()

        pick("끄기")

        rule.onNodeWithText("자막 싱크").assertDoesNotExist()
        rule.onNode(desc(LATER)).assertDoesNotExist()
    }

    @Test
    fun whilePaused_shiftingLaterSwapsTheShownCueAtOnce() {
        ShadowTrackPlayer.positionMs = 2_500
        show(videoWithCues())
        awaitText("two")
        rule.runOnIdle { viewModel.pause() }
        openMenu()

        repeat(10) { tap(LATER) }

        awaitText("one")
        rule.onNodeWithText("two", useUnmergedTree = true).assertDoesNotExist()
    }

    private companion object {
        const val EARLIER = "자막을 0.1초 빨리 표시"
        const val LATER = "자막을 0.1초 늦게 표시"
        const val RESET = "자막 싱크 초기화"
    }
}
