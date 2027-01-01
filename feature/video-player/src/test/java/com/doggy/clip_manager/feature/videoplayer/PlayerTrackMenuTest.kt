package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi")
class PlayerTrackMenuTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun choice(label: String): SemanticsMatcher = hasText(label) and isSelectable()

    private fun openMenu(state: PlayerUiState, calls: Calls = Calls()) {
        rule.setPlayer(state, calls)
        rule.onNode(desc(Desc.MORE)).performClick()
        rule.waitForIdle()
    }

    private fun pick(label: String) {
        rule.onNode(choice(label)).performScrollTo().performClick()
        rule.waitForIdle()
    }

    @Test
    fun audioSection_namesTracksByLanguageAndMarksTheCurrentOne() {
        openMenu(harnessBaseState.copy(tracks = fixtureTracks))

        rule.onNodeWithText("오디오").assertExists()
        rule.onNode(choice("영어")).assertIsSelected()
        rule.onNode(choice("한국어")).assertIsNotSelected()
    }

    @Test
    fun choosingAnAudioTrack_reportsItsStreamIndex() {
        val calls = Calls()
        openMenu(harnessBaseState.copy(tracks = fixtureTracks), calls)

        pick("한국어")

        assertEquals(listOf(2), calls.audioTracks)
    }

    @Test
    fun fileWithoutAudioTracks_hasNoAudioSection() {
        openMenu(harnessBaseState)

        rule.onNodeWithText("오디오").assertDoesNotExist()
    }

    @Test
    fun subtitleSection_listsOffTheSrtFileAndEmbeddedTracksWithTheCurrentOneMarked() {
        openMenu(harnessBaseState.copy(tracks = fixtureTracks))

        rule.onNode(choice("끄기")).assertIsNotSelected()
        rule.onNode(choice("Test Video.srt")).assertIsNotSelected()
        rule.onNodeWithText("외부 자막 파일").assertExists()
        rule.onNode(choice("트랙 1")).assertIsSelected()
    }

    @Test
    fun choosingSubtitles_reportsOffTheSrtFileAndAnEmbeddedTrack() {
        val calls = Calls()
        openMenu(harnessBaseState.copy(tracks = fixtureTracks), calls)

        pick("끄기")
        pick("Test Video.srt")
        pick("트랙 1")

        assertEquals(listOf(SubtitleChoice.Off, SubtitleChoice.External("Test Video.srt"), SubtitleChoice.Embedded(3)), calls.subtitleChoices)
    }

    @Test
    fun bitmapSubtitle_isListedDisabledAndSaysWhy() {
        val calls = Calls()
        openMenu(harnessBaseState.copy(tracks = fixtureTracks), calls)

        rule.onNode(choice("PGS · 일본어")).performScrollTo().assertIsNotEnabled().performClick()

        rule.onNodeWithText("지원하지 않는 형식").assertExists()
        assertEquals(emptyList<SubtitleChoice>(), calls.subtitleChoices)
    }

    @Test
    fun fileWithoutSubtitles_offersOnlyOffAndSaysWhy() {
        openMenu(harnessBaseState)

        rule.onNode(choice("끄기")).assertIsSelected()
        rule.onNodeWithText("같은 이름의 자막 파일이나 내장 자막이 없습니다").assertExists()
    }
}
