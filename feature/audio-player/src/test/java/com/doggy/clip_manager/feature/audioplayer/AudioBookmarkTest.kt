package com.doggy.clip_manager.feature.audioplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.Bookmark
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-160dpi")
class AudioBookmarkTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val lesson = audio("lesson.mp3")
    private val bed = AudioTestBed()
    private val player = FakePlayer()
    private var playback: AudioPlayback? = null

    @After
    fun end() {
        playback?.close()
    }

    private fun show(request: OpenRequest.File = lesson) {
        playback = rule.setScreen(FakeNavigator(request), player, bed)
        rule.waitForIdle()
    }

    private fun showIdentified(vararg positions: Long): List<Long> {
        val fingerprint = bed.identified(lesson)
        val ids = runBlocking { positions.map { bed.metadata.addBookmark(fingerprint, MediaKind.AUDIO, it) } }
        show()
        return ids
    }

    private fun stored(fingerprint: String = "fp-lesson.mp3"): List<Bookmark> =
        runBlocking { bed.metadata.observeBookmarks(fingerprint).first() }

    private fun assertMarks(count: Int) {
        rule.onAllNodesWithTag(BOOKMARK_MARKER_TAG, useUnmergedTree = true).assertCountEquals(count)
    }

    private fun openList() {
        rule.onNodeWithContentDescription("북마크 추가").performTouchInput { longClick() }
        rule.waitForIdle()
    }

    @Test
    fun tappingTheBookmark_marksTheCurrentPosition() {
        showIdentified()
        rule.runOnIdle { player.reach(60_000) }

        rule.onNodeWithContentDescription("북마크 추가").performClick()
        rule.waitForIdle()

        assertEquals(listOf(60_000L to MediaKind.AUDIO), stored().map { it.position to it.kind })
        assertMarks(1)
    }

    @Test
    fun aTrackInsideAnArchive_canBeMarked() {
        val album = zipOf("marked.zip", "track.mp3" to "sound".toByteArray())
        show(OpenRequest.File(FileOperationSource.Archived(album, "track.mp3")))
        rule.waitRunningMain(5_000) { playback?.state?.value?.fingerprint != null }

        rule.onNodeWithContentDescription("북마크 추가").performClick()
        rule.waitForIdle()

        assertEquals(1, stored(checkNotNull(playback?.state?.value?.fingerprint)).size)
    }

    @Test
    fun aFileWithoutAnIdentity_cannotBeMarked() {
        show()

        rule.onNodeWithContentDescription("북마크 추가").assertIsNotEnabled()
    }

    @Test
    fun pickingABookmarkFromTheList_goesThereAndClosesTheList() {
        showIdentified(30_000, 90_000)

        openList()
        rule.onNodeWithText("1:30").performClick()
        rule.waitForIdle()

        assertEquals(90_000L, player.currentPosition)
        rule.onNodeWithText("북마크").assertDoesNotExist()
    }

    @Test
    fun anEmptyList_saysSo() {
        showIdentified()

        openList()

        rule.onNodeWithText("북마크가 없습니다").assertExists()
    }

    @Test
    fun writingANote_showsItInTheList() {
        showIdentified(30_000)
        openList()

        rule.onNodeWithContentDescription("메모 고치기").performClick()
        rule.onNode(hasSetTextAction()).performTextReplacement(" 후렴 시작 ")
        rule.onNodeWithText("저장").performClick()
        rule.waitForIdle()

        rule.onNodeWithText("후렴 시작").assertExists()
        assertEquals("후렴 시작", stored().single().name)
    }

    @Test
    fun clearingANote_leavesTheTimeOnly() {
        val (id) = showIdentified(30_000)
        runBlocking { bed.fileInfo.renameBookmark(id, "후렴") }
        openList()

        rule.onNodeWithContentDescription("메모 고치기").performClick()
        rule.onNode(hasSetTextAction()).performTextReplacement("  ")
        rule.onNodeWithText("저장").performClick()
        rule.waitForIdle()

        rule.onNodeWithText("후렴").assertDoesNotExist()
        assertEquals(null, stored().single().name)
    }

    @Test
    fun deletingABookmark_removesItAndItsMark() {
        showIdentified(30_000)
        assertMarks(1)
        openList()

        rule.onNodeWithContentDescription("북마크 삭제").performClick()
        rule.waitForIdle()

        assertEquals(emptyList<Bookmark>(), stored())
        assertMarks(0)
    }

    @Test
    fun releasingTheSliderNearABookmark_landsOnIt() {
        showIdentified(88_000)
        rule.onNodeWithContentDescription("북마크 추가").assertIsEnabled()

        rule.onNodeWithTag(SEEK_SLIDER_TAG).performTouchInput {
            down(Offset(width * 0.25f, centerY))
            moveTo(center)
            up()
        }
        rule.waitRunningMain(5_000) { player.currentPosition != 0L }

        assertEquals(88_000L, player.currentPosition)
    }

    @Test
    fun snapping_reachesOneTwentyFifthOfTheLengthBetweenTwoAndSixSeconds() {
        val marks = listOf(Bookmark(1, "fp", MediaKind.AUDIO, 50_000))

        assertEquals(50_000L, snappedToBookmark(48_000, 20_000, marks))
        assertEquals(47_999L, snappedToBookmark(47_999, 20_000, marks))
        assertEquals(50_000L, snappedToBookmark(54_000, 100_000, marks))
        assertEquals(54_001L, snappedToBookmark(54_001, 100_000, marks))
        assertEquals(50_000L, snappedToBookmark(56_000, 3_600_000, marks))
        assertEquals(56_001L, snappedToBookmark(56_001, 3_600_000, marks))
    }
}
