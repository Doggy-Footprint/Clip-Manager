package com.doggy.clip_manager.feature.trash

import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.doggy.clip_manager.core.data.operation.TrashEntry
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        assertFalse(emptied)
        composeTestRule.onNodeWithText("2개를 완전히 지웁니다. 되돌릴 수 없습니다.").assertIsDisplayed()
        composeTestRule.onNodeWithText("취소").performClick()
        composeTestRule.onNodeWithText("one.txt").assertIsDisplayed()

        composeTestRule.onNodeWithText("비우기").performClick()
        composeTestRule.onNodeWithText("비우기").performClick()

        assertTrue(emptied)
    }

    @Test
    fun anEmptyTrash_cannotBeEmptied() {
        composeTestRule.setContent { TrashDialog(entries = emptyList(), onRestore = {}, onEmpty = {}, onDismiss = {}) }

        composeTestRule.onNodeWithText("비우기").assertIsNotEnabled()
    }

    @Test
    fun everyItem_saysWhereItWasAndHowLongItIsKept() {
        val now = TimeUnit.DAYS.toMillis(100)
        val shown = listOf(
            entries[0].copy(deletedAtMillis = now - TimeUnit.HOURS.toMillis(3)),
            entries[0].copy(id = "id-3", originalParent = Environment.getExternalStorageDirectory().path, deletedAtMillis = now - TimeUnit.DAYS.toMillis(2)),
            entries[1].copy(deletedAtMillis = now - TimeUnit.DAYS.toMillis(7) - 1, archiveOrigin = "/storage/books/book.zip"),
        )
        composeTestRule.setContent { TrashDialog(entries = shown, onRestore = {}, onEmpty = {}, onDismiss = {}, now = now) }

        composeTestRule.onNodeWithText("one · 7일 남음").assertIsDisplayed()
        composeTestRule.onNodeWithText("내장 저장소 · 5일 남음").assertIsDisplayed()
        composeTestRule.onNodeWithText("book.zip · 오늘 지워짐").assertIsDisplayed()
    }
}
