package com.doggy.clip_manager.feature.media_grid

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp")
class MediaGridRangeSelectionTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createComposeRule()

    private val restoration = StateRestorationTester(composeTestRule)
    private val entries = listOf("a", "b", "c", "d", "e", "f").map { mediaEntry(it) }
    private var cards by mutableStateOf(entries.toCards())
    private lateinit var operations: OperationViewModel

    @Before
    fun openTheGrid() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val archives = ArchiveRepository()
        operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        restoration.setContent {
            MediaGridScreen(
                uiState = MediaGridUiState.Success(cards),
                permissionGranted = true,
                onRequestPermission = {},
                onOpen = {},
                operations = operations,
            )
        }
    }

    private fun tap(title: String) {
        composeTestRule.onNodeWithText(title).performClick()
        composeTestRule.waitForIdle()
    }

    private fun longPress(title: String) {
        composeTestRule.onNodeWithText(title).performTouchInput { longClick() }
        composeTestRule.waitForIdle()
    }

    private fun selectedNames() = operations.selected.value.map { it.name }

    @Test
    fun longPressOnASecondItem_selectsEverythingUpToIt_downAndUp() {
        longPress("c")
        assertEquals(listOf("c"), selectedNames())

        longPress("e")
        assertEquals(listOf("c", "d", "e"), selectedNames())

        longPress("b")
        assertEquals(listOf("c", "d", "e", "b"), selectedNames())
    }

    @Test
    fun range_startsAtTheItemThatWasTappedLast() {
        longPress("a")
        tap("d")

        longPress("f")

        assertEquals(listOf("a", "d", "e", "f"), selectedNames())
    }

    @Test
    fun longPressAfterAnItemWasDeselected_addsOnlyTheNewItem() {
        longPress("a")
        tap("b")
        tap("b")

        longPress("e")

        assertEquals(listOf("a", "e"), selectedNames())
    }

    @Test
    fun longPressInANewSelection_forgetsTheItemTouchedInTheOldOne() {
        longPress("a")
        composeTestRule.runOnUiThread { operations.clearSelection() }
        composeTestRule.waitForIdle()

        longPress("d")

        assertEquals(listOf("d"), selectedNames())
    }

    @Test
    fun longPressAfterTheLastItemLeftTheList_addsOnlyTheNewItem() {
        longPress("b")
        cards = cards.filterNot { it.name == "b" }
        composeTestRule.waitForIdle()

        longPress("e")

        assertEquals(listOf("b", "e"), selectedNames())
    }

    @Test
    fun rangeAcrossAMergedCard_takesAllOfItsFiles() {
        cards = listOf(MediaCard(entries[0]), MediaCard(listOf(CardFile(entries[1]), CardFile(entries[4]))), MediaCard(entries[2]))
        composeTestRule.waitForIdle()
        longPress("a")

        longPress("c")

        assertEquals(listOf("a", "b", "e", "c"), selectedNames())
    }

    @Test
    fun range_stillStartsAtTheLastItem_afterTheScreenIsRestored() {
        longPress("b")
        restoration.emulateSavedInstanceStateRestore()

        longPress("d")

        assertEquals(listOf("b", "c", "d"), selectedNames())
    }

    @Test
    fun invert_swapsTheSelection_andAFullOneEndsEmptyInSelectionMode() {
        longPress("b")
        longPress("d")

        tap("반전")
        assertEquals(listOf("a", "e", "f"), selectedNames())

        tap("전체 선택")
        tap("반전")
        assertEquals(emptyList<String>(), selectedNames())
        assertTrue(operations.selectionMode.value)
        composeTestRule.onNodeWithText("선택 해제 (0)").assertIsDisplayed()
    }

    @Test
    fun invert_leavesAPickedMergedCardOut_andTakesAllFilesOfAnUnpickedOne() {
        cards = listOf(MediaCard(entries[0]), MediaCard(listOf(CardFile(entries[1]), CardFile(entries[4]))), MediaCard(entries[2]))
        composeTestRule.waitForIdle()
        longPress("c")

        tap("반전")
        assertEquals(listOf("a", "b", "e"), selectedNames())

        tap("반전")
        assertEquals(listOf("c"), selectedNames())
    }

    @Test
    fun rangeAndInvert_overTenThousandFiles_takeTheWholeLibrary() {
        val many = List(10_000) { mediaEntry("clip $it") }.toCards()
        composeTestRule.runOnUiThread {
            operations.selectAll(many.first().sources)
            operations.selectAll(many.sourcesUpTo(many.last(), many.first().entry.uri, operations.selected.value))
        }

        assertEquals(10_000, operations.selected.value.size)
        assertEquals(emptyList<Any>(), many.sourcesOutside(operations.selected.value))
    }
}
