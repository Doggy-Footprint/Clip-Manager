package com.doggy.clip_manager.feature.trash

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.doggy.clip_manager.core.data.operation.TrashEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrashDialogTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val entries = listOf(
        TrashEntry(id = "id-1", name = "one.txt", originalParent = "/storage/one", archiveOrigin = null, deletedAtMillis = 1L),
        TrashEntry(id = "id-2", name = "two.txt", originalParent = "/storage/two", archiveOrigin = null, deletedAtMillis = 2L),
    )

    @Test
    fun restoreButton_invokesOnRestoreWithTheEntryId() {
        val singleEntry = listOf(entries[0])
        var restoredId: String? = null
        composeTestRule.setContent {
            TrashDialog(entries = singleEntry, onRestore = { restoredId = it }, onEmpty = {}, onDismiss = {})
        }

        composeTestRule.onNodeWithText("one.txt").assertExists()
        composeTestRule.onNodeWithText("복원").performClick()

        assertEquals("id-1", restoredId)
    }

    @Test
    fun saysHowLongTrashIsKept_withAndWithoutEntries() {
        var shown by mutableStateOf(entries)
        composeTestRule.setContent {
            TrashDialog(entries = shown, onRestore = {}, onEmpty = {}, onDismiss = {})
        }

        composeTestRule.onNodeWithText("휴지통의 항목은 7일 후 자동으로 지워집니다").assertIsDisplayed()
        shown = emptyList()
        composeTestRule.onNodeWithText("휴지통의 항목은 7일 후 자동으로 지워집니다").assertIsDisplayed()
    }

    @Test
    fun emptyButton_invokesOnEmpty() {
        var emptied = false
        composeTestRule.setContent {
            TrashDialog(entries = entries, onRestore = {}, onEmpty = { emptied = true }, onDismiss = {})
        }

        composeTestRule.onNodeWithText("비우기").performClick()

        assertTrue(emptied)
    }
}
