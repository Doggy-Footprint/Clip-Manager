package com.doggy.clip_manager.feature.browser

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.operation.OperationViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp")
class BrowserScreenRangeSelectionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val dir = File("/storage/emulated/0/Docs")
    private val restoration = StateRestorationTester(composeTestRule)
    private val operations: OperationViewModel = run {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val archives = ArchiveRepository()
        OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
    }
    private var entries by mutableStateOf(files("a", "b", "c", "d", "e"))
    private var search by mutableStateOf<FolderSearch?>(null)
    private var layout by mutableStateOf(EntryLayout.LIST)
    private var compact by mutableStateOf(false)

    private fun files(vararg names: String): List<FileEntry> = names.map { FileEntry(File(dir, it), isDirectory = false, isVideo = false) }

    private fun show() {
        restoration.setContent {
            BrowserScreen(
                uiState = BrowserUiState.Success(currentDir = dir, root = dir, entries = entries, layout = layout),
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

    private fun tap(text: String) {
        composeTestRule.onNodeWithText(text).performClick()
        composeTestRule.waitForIdle()
    }

    private fun longPress(text: String) {
        composeTestRule.onNodeWithText(text).performTouchInput { longClick() }
        composeTestRule.waitForIdle()
    }

    private fun selected(): List<String> = operations.selected.value.map { it.name }.sorted()

    @Test
    fun longPressOnASecondItem_selectsEverythingUpToTheFirst() {
        show()

        longPress("b")
        longPress("d")

        assertEquals(listOf("b", "c", "d"), selected())
        composeTestRule.onNodeWithText("선택 해제 (3)").assertIsDisplayed()
    }

    @Test
    fun longPressAboveTheFirstItem_selectsUpwardsInTheGridToo() {
        layout = EntryLayout.GRID
        show()

        longPress("d")
        longPress("b")

        assertEquals(listOf("b", "c", "d"), selected())
    }

    @Test
    fun theRangeStartsAtTheLastItemTapped_andKeepsWhatWasSelected() {
        show()
        longPress("a")
        tap("c")

        longPress("e")

        assertEquals(listOf("a", "c", "d", "e"), selected())
    }

    @Test
    fun aFurtherLongPressGoesOnFromTheEndOfTheRange() {
        show()
        longPress("a")
        longPress("c")

        longPress("e")

        assertEquals(listOf("a", "b", "c", "d", "e"), selected())
    }

    @Test
    fun longPressOnTheLastTouchedItem_keepsItSelected() {
        show()
        longPress("b")

        longPress("b")

        assertEquals(listOf("b"), selected())
    }

    @Test
    fun whenTheLastTouchedItemLeftTheList_onlyTheNewItemIsAdded() {
        show()
        longPress("b")
        tap("c")
        composeTestRule.runOnIdle { entries = files("a", "b", "d", "e") }

        longPress("e")

        assertEquals(listOf("b", "c", "e"), selected())
    }

    @Test
    fun aNewSelectionForgetsWhereTheOldOneEnded() {
        show()
        longPress("a")
        tap("선택 해제 (1)")
        tap("선택")

        longPress("d")

        assertEquals(listOf("d"), selected())
    }

    @Test
    fun inSearchResults_theRangeFollowsTheResultOrder() {
        search = FolderSearch("x", results = files("x9", "x1", "x5", "x3"), complete = true)
        show()

        longPress("x1")
        longPress("x3")

        assertEquals(listOf("x1", "x3", "x5"), selected())
    }

    @Test
    fun afterTheScreenIsRecreated_theRangeStillStartsAtTheLastTouchedItem() {
        show()
        longPress("b")

        restoration.emulateSavedInstanceStateRestore()
        longPress("d")

        assertEquals(listOf("b", "c", "d"), selected())
    }

    @Test
    fun inTenThousandItems_aRangeFromEndToEndSelectsThemAll() {
        val names = List(10_000) { "f%05d".format(it) }
        entries = files(*names.toTypedArray())
        show()
        longPress(names.first())

        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(names.lastIndex)
        longPress(names.last())

        assertEquals(names, selected())
    }

    @Test
    fun invert_swapsTheSelectionAndBack() {
        show()
        longPress("b")
        tap("d")

        tap("반전")
        assertEquals(listOf("a", "c", "e"), selected())

        tap("반전")
        assertEquals(listOf("b", "d"), selected())
    }

    @Test
    fun invertingAFullSelection_leavesNothingSelectedInSelectionMode() {
        show()
        longPress("b")
        tap("전체 선택")

        tap("반전")

        assertEquals(emptyList<String>(), selected())
        composeTestRule.onNodeWithText("선택 해제 (0)").assertIsDisplayed()
    }

    @Test
    fun invert_inSearchResults_takesOnlyTheOtherResults() {
        search = FolderSearch("x", results = files("x1", "x2", "x3"), complete = true)
        show()
        longPress("x2")

        tap("반전")

        assertEquals(listOf("x1", "x3"), selected())
    }

    @Test
    fun outsideSelectionMode_theItemMenuOffersNoRange() {
        show()

        composeTestRule.onNodeWithContentDescription("c 메뉴").performClick()

        composeTestRule.onNodeWithText("정보").assertExists()
        composeTestRule.onNodeWithText("여기까지 선택").assertDoesNotExist()
    }

    @Test
    fun inTheCompactStrip_whereLongPressOpensTheMenu_theMenuSelectsTheRange() {
        compact = true
        show()
        composeTestRule.runOnIdle { operations.enterSelection() }
        tap("a")

        longPress("c")
        tap("여기까지 선택")

        assertEquals(listOf("a", "b", "c"), selected())
    }
}
