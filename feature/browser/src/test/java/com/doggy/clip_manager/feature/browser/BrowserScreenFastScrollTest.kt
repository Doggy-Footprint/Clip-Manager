package com.doggy.clip_manager.feature.browser

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class BrowserScreenFastScrollTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val dir = File("/storage/emulated/0/Docs")
    private val entries = List(300) { FileEntry(File(dir, "f%03d".format(it)), isDirectory = false, isVideo = false) }

    private fun show(
        layout: EntryLayout = EntryLayout.LIST,
        compact: Boolean = false,
        search: FolderSearch? = null,
        shown: List<FileEntry> = entries,
        archive: ArchiveLocation? = null,
    ) {
        val archives = ArchiveRepository()
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            BrowserScreen(
                uiState = BrowserUiState.Success(currentDir = dir, root = dir, entries = shown, layout = layout, archive = archive),
                permissionGranted = true,
                onRequestPermission = {},
                onEntryClick = {},
                onNavigateUp = {},
                compact = compact,
                operations = operations,
                search = search,
                onSearchChange = {},
            )
        }
        composeTestRule.waitForIdle()
    }

    private fun scrollAndStop() {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.onNode(hasScrollToIndexAction()).performTouchInput {
            down(center)
            repeat(5) { moveBy(Offset(0f, -12f)) }
            advanceEventTime(300)
            move()
            up()
        }
        composeTestRule.mainClock.advanceTimeBy(200)
    }

    private fun menuButtons() = composeTestRule.onAllNodes(hasContentDescription(" 메뉴", substring = true))

    private fun menuButtonBesideTheBar(): Int? {
        val bar = composeTestRule.onNodeWithContentDescription(BAR).assertIsDisplayed().getUnclippedBoundsInRoot()
        return menuButtons().fetchSemanticsNodes().indices.lastOrNull { index ->
            menuButtons()[index].getUnclippedBoundsInRoot().let { (it.top + it.bottom) / 2 in bar.top..bar.bottom }
        }
    }

    private fun openTheMenuBesideTheBar() {
        val beside = generateSequence { scrollAndStop() }.take(20).firstNotNullOf { menuButtonBesideTheBar() }

        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.onNodeWithContentDescription(BAR).assertIsDisplayed()
        menuButtons()[beside].performClick()

        composeTestRule.onNodeWithText("정보").assertExists()
    }

    @Test
    fun whileTheBarShows_theMenuButtonBesideItInTheListStillOpens() {
        show()

        openTheMenuBesideTheBar()
    }

    @Test
    fun whileTheBarShows_theMenuButtonBesideItInTheGridStillOpens() {
        show(EntryLayout.GRID)

        openTheMenuBesideTheBar()
    }

    @Test
    fun whileTheBarShows_theMenuButtonBesideItInSearchResultsStillOpens() {
        show(search = FolderSearch("f", results = entries, complete = true))

        openTheMenuBesideTheBar()
    }

    @Test
    fun draggingTheBarDown_reachesTheLastEntry() {
        show()
        scrollAndStop()

        composeTestRule.onNodeWithContentDescription(BAR).performTouchInput {
            down(center)
            moveBy(Offset(0f, 10f))
            moveBy(Offset(0f, 2_000f))
            up()
        }
        composeTestRule.mainClock.advanceTimeBy(500)

        composeTestRule.onNodeWithText("f299").assertIsDisplayed()
    }

    @Test
    fun theCompactStrip_hasNoBar() {
        show(compact = true)
        scrollAndStop()

        composeTestRule.onAllNodesWithContentDescription(BAR).assertCountEquals(0)
    }

    private fun copied(): String = context.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text.toString()

    private fun copyPathOf(name: String) {
        composeTestRule.onNodeWithContentDescription("$name 메뉴").performClick()
        composeTestRule.onNodeWithText("경로 복사").performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun copyPath_putsTheFullPathOfAFolderOnTheClipboard() {
        show(shown = listOf(FileEntry(File(dir, "여행 2025"), isDirectory = true, isVideo = false)))

        copyPathOf("여행 2025")

        assertEquals("/storage/emulated/0/Docs/여행 2025", copied())
        assertEquals(null, ShadowToast.getLatestToast())
    }

    @Test
    @Config(sdk = [29])
    fun copyPath_saysSoWhereTheSystemDoesNot() {
        show(shown = entries.take(1))

        copyPathOf("f000")

        assertEquals("/storage/emulated/0/Docs/f000", copied())
        assertEquals("경로를 복사했습니다", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun anEntryInsideAnArchive_hasNoPathToCopy() {
        val pack = File(dir, "pack.zip")
        val inside = ArchiveLocation(pack, "", password = null, readOnly = false, source = FileOperationSource.Local(pack), picturesOnly = false)
        show(shown = listOf(FileEntry(File(pack, "a.txt"), isDirectory = false, isVideo = false)), archive = inside)

        composeTestRule.onNodeWithContentDescription("a.txt 메뉴").performClick()

        composeTestRule.onNodeWithText("정보").assertExists()
        composeTestRule.onAllNodesWithText("경로 복사").assertCountEquals(0)
    }
}

private const val BAR = "빠른 스크롤"
