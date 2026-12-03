package com.doggy.clip_manager.feature.browser

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenSlot
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import org.junit.Assert.assertEquals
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
class BrowserScreenRouteSearchTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val navigator = RecordingNavigator()
    private lateinit var root: File

    @Before
    fun showRoute() {
        root = tempFolder.newFolder("search-root")
        File(root, "photos").mkdir()
        File(root, "Trip2025").mkdir()
        File(root, "trip-notes.txt").writeText("n")
        File(root, "photos/trip.pdf").writeText("p")
        File(root, "photos/other.txt").writeText("o")
        File(root, "Trip2025/inside.txt").writeText("i")
        Shadows.shadowOf(composeTestRule.activity.application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE)
        val context = composeTestRule.activity
        val archives = ArchiveRepository()
        val browserViewModel = BrowserViewModel(TestDirFileRepository(root), archives, InMemoryListingOptionsStore(), InMemoryBookmarkStore())
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            BrowserScreenRoute(navigator = navigator, viewModel = browserViewModel, operations = operations)
        }
        composeTestRule.waitUntil(5_000) { shows("trip-notes.txt") }
    }

    private fun shows(text: String): Boolean = composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun searchOpen(): Boolean =
        composeTestRule.onAllNodesWithContentDescription("검색 닫기").fetchSemanticsNodes().isNotEmpty()

    private fun tap(text: String) {
        composeTestRule.waitUntil(5_000) { shows(text) }
        composeTestRule.onNodeWithText(text).performClick()
        composeTestRule.waitForIdle()
    }

    private fun search(query: String) {
        composeTestRule.onNodeWithContentDescription("검색").performClick()
        composeTestRule.waitUntil(5_000) { searchOpen() }
        composeTestRule.onNode(hasSetTextAction()).performTextInput(query)
    }

    private fun pressBack() {
        composeTestRule.runOnUiThread { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()
    }

    @Test
    fun search_X9_listsMatchesFromSubfoldersWithTheirFolder_andAFileOpensWithTheResultsAsItsQueue() {
        search("TRIP")
        composeTestRule.waitUntil(5_000) { shows("trip.pdf") }
        composeTestRule.onNodeWithText("내장 저장소/photos").assertExists()

        tap("trip.pdf")

        val pdf = OpenRequest.File(FileOperationSource.Local(File(root, "photos/trip.pdf")))
        val notes = OpenRequest.File(FileOperationSource.Local(File(root, "trip-notes.txt")))
        assertEquals(OpenSlot(pdf, listOf(notes, pdf)), navigator.opened.single())
    }

    @Test
    fun search_X9_aFolderResultOpensThatFolderAndClosesSearch() {
        search("trip")

        tap("Trip2025")

        composeTestRule.waitUntil(5_000) { shows("inside.txt") && !searchOpen() }
        composeTestRule.onNodeWithContentDescription("검색").assertExists()
    }

    @Test
    fun search_X9_backClosesSearchBeforeLeavingTheFolder() {
        tap("photos")
        composeTestRule.waitUntil(5_000) { shows("other.txt") }
        search("zzz")
        composeTestRule.waitUntil(5_000) { shows("일치하는 항목이 없습니다") }

        pressBack()

        composeTestRule.waitUntil(5_000) { !searchOpen() && shows("other.txt") }

        pressBack()

        composeTestRule.waitUntil(5_000) { shows("trip-notes.txt") }
    }
}
