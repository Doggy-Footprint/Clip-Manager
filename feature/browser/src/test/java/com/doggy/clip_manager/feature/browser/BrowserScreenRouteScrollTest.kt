package com.doggy.clip_manager.feature.browser

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class BrowserScreenRouteScrollTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val folders = (0 until 40).map { "d%02d".format(it) }
    private val files = (0 until 40).map { "f%02d.txt".format(it) }
    private lateinit var browserViewModel: BrowserViewModel

    private fun longTree(): File {
        val root = tempFolder.newFolder("scroll-root")
        folders.forEach { File(root, it).mkdir() }
        files.forEach { File(root, "d30/$it").writeText(it) }
        return root
    }

    private fun showRoute(root: File) {
        Shadows.shadowOf(composeTestRule.activity.application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE)
        val context = composeTestRule.activity
        val archives = ArchiveRepository()
        browserViewModel = BrowserViewModel(TestDirFileRepository(root), archives, InMemoryListingOptionsStore(), InMemoryBookmarkStore())
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            BrowserScreenRoute(navigator = RecordingNavigator(), viewModel = browserViewModel, operations = operations)
        }
        composeTestRule.waitUntil(5_000) { shows(folders.first()) }
    }

    private fun shows(text: String): Boolean = composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun clickable(text: String): SemanticsMatcher = hasText(text) and hasClickAction()

    private fun tap(text: String) {
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(clickable(text)).fetchSemanticsNodes().size == 1 }
        composeTestRule.onNode(clickable(text)).performClick()
        composeTestRule.waitForIdle()
    }

    private fun scrollTo(index: Int) {
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(index)
        composeTestRule.waitForIdle()
    }

    private fun pressBack() {
        composeTestRule.runOnUiThread { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()
    }

    private fun openScrolledFolder(): File {
        val root = longTree()
        showRoute(root)
        scrollTo(30)
        tap("d30")
        composeTestRule.waitUntil(5_000) { !shows("d31") }
        return root
    }

    private fun shown(): BrowserUiState.Success? = browserViewModel.uiState.value as? BrowserUiState.Success

    private fun chooseDescending() {
        tap("이름 ↑")
        tap("내림차순")
        composeTestRule.waitUntil(5_000) { shown()?.options?.descending == true }
        composeTestRule.waitForIdle()
    }

    private fun assertFirstVisibleIsKept() {
        composeTestRule.onNode(clickable("d30")).assertIsDisplayed()
        composeTestRule.onNodeWithText(folders.first()).assertDoesNotExist()
    }

    @Test
    fun scroll_R1_aFolderOpensAtItsTop_andUpReturnsToWhereTheParentWasLeft() {
        openScrolledFolder()

        composeTestRule.onNodeWithText(files.first()).assertIsDisplayed()

        pressBack()

        composeTestRule.waitUntil(5_000) { shows("d31") }
        composeTestRule.onNode(clickable("d30")).assertIsDisplayed()
        composeTestRule.onNodeWithText(folders.first()).assertDoesNotExist()
    }

    @Test
    fun scroll_R1_aBreadcrumbOpensTheFolderAtItsTop() {
        openScrolledFolder()

        tap("내장 저장소")

        composeTestRule.waitUntil(5_000) { shows(folders.first()) }
        composeTestRule.onNodeWithText(folders.first()).assertIsDisplayed()
    }

    @Test
    fun scroll_R1_reopeningAFolderLeftByUpStartsAtItsTop() {
        openScrolledFolder()
        scrollTo(20)
        pressBack()
        composeTestRule.waitUntil(5_000) { shows("d31") }

        tap("d30")

        composeTestRule.waitUntil(5_000) { !shows("d31") }
        composeTestRule.onNodeWithText(files.first()).assertIsDisplayed()
    }

    @Test
    fun scroll_R3_aNewSortOrderShowsTheFolderFromItsNewFirstEntry() {
        showRoute(longTree())

        chooseDescending()

        composeTestRule.onNodeWithText(folders.last()).assertIsDisplayed()
    }

    @Test
    fun scroll_R3_showingHiddenFilesShowsTheFolderFromItsNewFirstEntry() {
        val root = longTree()
        File(root, ".hidden_dir").mkdir()
        showRoute(root)

        composeTestRule.onNodeWithContentDescription("더보기").performClick()
        tap("숨김 파일 표시")
        composeTestRule.waitUntil(5_000) { shown()?.options?.showHidden == true }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(".hidden_dir").assertIsDisplayed()
    }

    @Test
    fun scroll_R3_upAfterANewSortOrderShowsTheParentFromItsNewFirstEntry() {
        val root = openScrolledFolder()
        chooseDescending()

        pressBack()
        composeTestRule.waitUntil(5_000) { shown()?.currentDir == root }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(folders.last()).assertIsDisplayed()
    }

    @Test
    fun scroll_R3_switchingBetweenListAndGridKeepsTheFirstVisibleEntry() {
        showRoute(longTree())
        scrollTo(30)

        composeTestRule.onNodeWithContentDescription("격자로 보기").performClick()
        composeTestRule.waitForIdle()
        assertFirstVisibleIsKept()

        composeTestRule.onNodeWithContentDescription("목록으로 보기").performClick()
        composeTestRule.waitForIdle()
        assertFirstVisibleIsKept()
    }

    @Test
    fun scroll_R3_aReloadThatAddsAnEntryAboveKeepsTheFirstVisibleEntry() {
        val root = longTree()
        showRoute(root)
        scrollTo(30)

        File(root, "c_new").mkdir()
        composeTestRule.runOnUiThread { browserViewModel.reload() }
        composeTestRule.waitUntil(5_000) { shown()?.entries.orEmpty().any { it.file.name == "c_new" } }
        composeTestRule.waitForIdle()

        assertFirstVisibleIsKept()
    }
}
