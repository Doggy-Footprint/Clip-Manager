package com.doggy.clip_manager.feature.browser

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.operation.SELECTION_MARK_TAG
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class BrowserScreenRouteGridTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val navigator = RecordingNavigator()
    private lateinit var root: File
    private lateinit var operations: OperationViewModel

    @Before
    fun createFolder() {
        root = tempFolder.newFolder("grid-root")
        File(root, "docs").mkdir()
        listOf("a.txt", "b.mp4", "c.pdf").forEach { File(root, it).writeText(it) }
    }

    private fun showRoute(store: InMemoryListingOptionsStore) {
        Shadows.shadowOf(composeTestRule.activity.application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val context = composeTestRule.activity
        val archives = ArchiveRepository()
        val browserViewModel = BrowserViewModel(TestDirFileRepository(root), archives, store, TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles)
        operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            BrowserScreenRoute(navigator = navigator, viewModel = browserViewModel, operations = operations)
        }
        composeTestRule.waitRunningMain(5_000) { shows("c.pdf") }
    }

    private fun shows(text: String): Boolean = composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun top(text: String): Float = composeTestRule.onNodeWithText(text).getUnclippedBoundsInRoot().top.value

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun grid_theToggleLaysEntriesOutSideBySideAndIsSaved() {
        val store = InMemoryListingOptionsStore()
        showRoute(store)
        assertNotEquals(top("docs"), top("a.txt"))

        composeTestRule.onNodeWithContentDescription("격자로 보기").performClick()
        composeTestRule.waitForIdle()

        assertEquals(EntryLayout.GRID, store.layout)
        assertEquals(top("docs"), top("a.txt"))

        composeTestRule.onNodeWithContentDescription("목록으로 보기").performClick()
        composeTestRule.waitForIdle()

        assertEquals(EntryLayout.LIST, store.layout)
        assertNotEquals(top("docs"), top("a.txt"))
    }

    @Test
    @Config(qualifiers = "w1184dp-h700dp")
    fun list_aWideWindowPutsRowsSideBySide() {
        showRoute(InMemoryListingOptionsStore())

        assertEquals(top("docs"), top("a.txt"))
        assertEquals(top("docs"), top("b.mp4"))
        assertNotEquals(top("docs"), top("c.pdf"))
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun selecting_marksEveryRow() {
        showRoute(InMemoryListingOptionsStore())
        composeTestRule.onAllNodesWithTag(SELECTION_MARK_TAG, useUnmergedTree = true).assertCountEquals(0)

        composeTestRule.onNodeWithText("a.txt").performTouchInput { longClick() }

        composeTestRule.onAllNodesWithTag(SELECTION_MARK_TAG, useUnmergedTree = true).assertCountEquals(4)
    }

    @Test
    fun grid_aCellOpensWithTheShownEntriesAsItsQueue() {
        showRoute(InMemoryListingOptionsStore(layout = EntryLayout.GRID))

        composeTestRule.onNodeWithText("c.pdf").performClick()
        composeTestRule.waitForIdle()

        assertEquals(
            listOf(
                OpenRequest.File(FileOperationSource.Local(File(root, "a.txt"))),
                OpenRequest.Video(File(root, "b.mp4").absolutePath),
                OpenRequest.File(FileOperationSource.Local(File(root, "c.pdf"))),
            ),
            navigator.opened.single().queue,
        )
    }

    @Test
    fun grid_longPressingACellSelectsIt() {
        showRoute(InMemoryListingOptionsStore(layout = EntryLayout.GRID))

        composeTestRule.onNodeWithText("a.txt").performTouchInput { longClick() }
        composeTestRule.waitForIdle()

        assertEquals(listOf(FileOperationSource.Local(File(root, "a.txt"))), operations.selected.value)
        composeTestRule.onNodeWithText("선택 해제 (1)").assertExists()
    }

    @Test
    fun grid_theCellMenuRunsTheRowActions() {
        showRoute(InMemoryListingOptionsStore(layout = EntryLayout.GRID))

        composeTestRule.onNodeWithContentDescription("a.txt 메뉴").performClick()
        composeTestRule.onNodeWithText("삭제").performClick()

        composeTestRule.waitRunningMain(5_000) { !File(root, "a.txt").exists() && !shows("a.txt") }
    }

    @Test
    fun grid_searchResultsShowAsCells() {
        showRoute(InMemoryListingOptionsStore(layout = EntryLayout.GRID))
        File(root, "docs/b-notes.txt").writeText("n")

        composeTestRule.onNodeWithContentDescription("검색").performClick()
        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodesWithContentDescription("검색 닫기").fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNode(hasSetTextAction()).performTextInput("b")
        composeTestRule.waitRunningMain(5_000) { shows("b-notes.txt") && shows("b.mp4") && !shows("c.pdf") }
        assertEquals(top("b.mp4"), top("b-notes.txt"))
    }
}
