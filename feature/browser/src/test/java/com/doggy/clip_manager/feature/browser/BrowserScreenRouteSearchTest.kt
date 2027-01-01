package com.doggy.clip_manager.feature.browser

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenSlot
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val navigator = RecordingNavigator()
    private val compact = mutableStateOf(false)
    private lateinit var root: File
    private lateinit var operations: OperationViewModel

    @Before
    fun showRoute() {
        root = tempFolder.newFolder("search-root")
        File(root, "photos").mkdir()
        File(root, "Trip2025").mkdir()
        File(root, "trip-notes.txt").writeText("n")
        File(root, "photos/trip.pdf").writeText("p")
        File(root, "photos/other.txt").writeText("o")
        File(root, "Trip2025/inside.txt").writeText("i")
        Shadows.shadowOf(composeTestRule.activity.application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val context = composeTestRule.activity
        val archives = ArchiveRepository()
        val browserViewModel = BrowserViewModel(TestDirFileRepository(root), archives, InMemoryListingOptionsStore(), TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles)
        operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            BrowserScreenRoute(compact = compact.value, navigator = navigator, viewModel = browserViewModel, operations = operations)
        }
        composeTestRule.waitRunningMain(5_000) { shows("trip-notes.txt") }
    }

    private fun shows(text: String): Boolean = composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun searchOpen(): Boolean =
        composeTestRule.onAllNodesWithContentDescription("검색 닫기").fetchSemanticsNodes().isNotEmpty()

    private fun tap(text: String) {
        composeTestRule.waitRunningMain(5_000) { shows(text) }
        composeTestRule.onNodeWithText(text).performClick()
        composeTestRule.waitForIdle()
    }

    private fun longPress(text: String) {
        composeTestRule.waitRunningMain(5_000) { shows(text) }
        composeTestRule.onNodeWithText(text).performTouchInput { longClick() }
        composeTestRule.waitForIdle()
    }

    private fun selectedHidden(): List<FileOperationSource> = operations.selected.value.filter { source ->
        source !is FileOperationSource.Local || !shows(source.file.name)
    }

    private fun search(query: String) {
        composeTestRule.onNodeWithContentDescription("검색").performClick()
        composeTestRule.waitRunningMain(5_000) { searchOpen() }
        composeTestRule.onNode(hasSetTextAction()).performTextInput(query)
    }

    private fun pressBack() {
        composeTestRule.runOnUiThread { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()
    }

    @Test
    fun search_listsMatchesFromSubfoldersWithTheirFolder_andAFileOpensWithTheResultsAsItsQueue() {
        search("TRIP")
        composeTestRule.waitRunningMain(5_000) { shows("trip.pdf") }
        composeTestRule.onNodeWithText("내장 저장소/photos").assertExists()

        tap("trip.pdf")

        val pdf = OpenRequest.File(FileOperationSource.Local(File(root, "photos/trip.pdf")))
        val notes = OpenRequest.File(FileOperationSource.Local(File(root, "trip-notes.txt")))
        assertEquals(OpenSlot(pdf, listOf(notes, pdf)), navigator.opened.single())
    }

    @Test
    fun search_aFolderResultOpensThatFolderAndClosesSearch() {
        search("trip")

        tap("Trip2025")

        composeTestRule.waitRunningMain(5_000) { shows("inside.txt") && !searchOpen() }
        composeTestRule.onNodeWithContentDescription("검색").assertExists()
    }

    @Test
    fun search_backClosesSearchBeforeLeavingTheFolder() {
        tap("photos")
        composeTestRule.waitRunningMain(5_000) { shows("other.txt") }
        search("zzz")
        composeTestRule.waitRunningMain(5_000) { shows("일치하는 항목이 없습니다") }

        pressBack()

        composeTestRule.waitRunningMain(5_000) { !searchOpen() && shows("other.txt") }

        pressBack()

        composeTestRule.waitRunningMain(5_000) { shows("trip-notes.txt") }
    }

    @Test
    fun search_closingSearch_leavesNoHiddenResultSelected() {
        search("trip")
        longPress("trip.pdf")
        composeTestRule.onNodeWithText("trip-notes.txt").performClick()
        composeTestRule.waitRunningMain(5_000) { shows("선택 해제 (2)") }

        composeTestRule.onNodeWithContentDescription("검색 닫기").performClick()
        composeTestRule.waitRunningMain(5_000) { !searchOpen() && shows("photos") }

        assertEquals(emptyList<FileOperationSource>(), selectedHidden())
        assertFalse(shows("선택 해제 (2)"))
    }

    @Test
    fun search_changingTheQuery_leavesNoHiddenResultSelected() {
        search("trip")
        longPress("trip.pdf")
        composeTestRule.waitRunningMain(5_000) { shows("선택 해제 (1)") }

        composeTestRule.onNode(hasSetTextAction()).performTextReplacement("trip-")
        composeTestRule.waitRunningMain(5_000) { shows("trip-notes.txt") && !shows("trip.pdf") }

        assertEquals(emptyList<FileOperationSource>(), selectedHidden())
        assertFalse(shows("선택 해제 (1)"))
    }

    @Test
    fun filter_withNoQuery_listsEveryMatchingFileUntilItIsClearedFromTheEmptyState() {
        search("")
        tap("폴더")
        composeTestRule.waitRunningMain(5_000) { shows("photos") && shows("Trip2025") && !shows("trip-notes.txt") }

        composeTestRule.onNodeWithText("1GB 이상").performScrollTo().performClick()
        composeTestRule.waitRunningMain(5_000) { shows("조건에 맞는 항목이 없습니다") }
        tap("필터 지우기")

        composeTestRule.waitRunningMain(5_000) { !shows("조건에 맞는 항목이 없습니다") && !shows("photos") }
        assertFalse(composeTestRule.onAllNodes(isSelected()).fetchSemanticsNodes().isNotEmpty())
        composeTestRule.onNode(hasSetTextAction()).performTextInput("trip*")
        composeTestRule.waitRunningMain(5_000) { shows("trip-notes.txt") && shows("trip.pdf") && shows("Trip2025") }
    }

    @Test
    fun filter_changingIt_leavesNoHiddenResultSelected() {
        search("trip")
        longPress("trip.pdf")
        composeTestRule.waitRunningMain(5_000) { shows("선택 해제 (1)") }

        tap("폴더")
        composeTestRule.waitRunningMain(5_000) { shows("Trip2025") && !shows("trip.pdf") }

        assertEquals(emptyList<FileOperationSource>(), selectedHidden())
        assertFalse(shows("선택 해제 (1)"))
    }

    private fun showKeyboard(visible: Boolean) {
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, if (visible) 200 else 0))
            .setVisible(WindowInsetsCompat.Type.ime(), visible)
            .build()
        composeTestRule.runOnUiThread {
            val view = composeTestRule.activity.window.decorView
            ViewCompat.dispatchApplyWindowInsets(view, insets)
        }
        composeTestRule.waitForIdle()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w800dp-h360dp-mdpi")
    fun filter_inALowWindow_theChipsMakeRoomWhileTheKeyboardIsOpen() {
        search("trip")
        composeTestRule.waitRunningMain(5_000) { shows("문서") }

        showKeyboard(true)
        composeTestRule.waitRunningMain(5_000) { !shows("문서") }

        showKeyboard(false)
        composeTestRule.waitRunningMain(5_000) { shows("문서") }
    }

    @Test
    @Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
    fun filter_inATallWindow_theChipsStayWhileTheKeyboardIsOpen() {
        search("trip")
        composeTestRule.waitRunningMain(5_000) { shows("문서") }

        showKeyboard(true)

        assertTrue(shows("문서"))
    }

    @Test
    fun search_staysOpenOnTheCompactSideAndBackThereClosesItInPlace() {
        tap("photos")
        composeTestRule.waitRunningMain(5_000) { shows("other.txt") }
        search("trip")
        composeTestRule.waitRunningMain(5_000) { shows("trip.pdf") && !shows("other.txt") }

        composeTestRule.runOnIdle { compact.value = true }

        composeTestRule.waitRunningMain(5_000) { shows("trip.pdf") && searchOpen() }
        composeTestRule.onNode(hasSetTextAction() and hasText("trip")).assertExists()

        pressBack()

        composeTestRule.waitRunningMain(5_000) { !searchOpen() && shows("other.txt") }

        composeTestRule.runOnIdle { compact.value = false }

        composeTestRule.waitRunningMain(5_000) { shows("other.txt") && !searchOpen() }
        assertFalse(shows("trip-notes.txt"))
    }
}
