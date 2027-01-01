package com.doggy.clip_manager.feature.trash

import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.doggy.clip_manager.core.data.operation.TrashEntry
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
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

    private val one = TrashEntry(id = "id-1", name = "one.txt", originalParent = "/storage/one", archiveOrigin = null, deletedAtMillis = 1L)
    private val two = TrashEntry(id = "id-2", name = "two.txt", originalParent = "/storage/two", archiveOrigin = null, deletedAtMillis = 2L)
    private val three = TrashEntry(id = "id-3", name = "three.txt", originalParent = "/storage/three", archiveOrigin = null, deletedAtMillis = 3L)

    private var entries by mutableStateOf(listOf(one, two, three))
    private var chosen by mutableStateOf(emptySet<String>())
    private var busy by mutableStateOf(false)
    private val restored = mutableListOf<List<String>>()
    private val deleted = mutableListOf<List<String>>()
    private val emptied = mutableListOf<List<String>>()

    private fun show(now: Long = System.currentTimeMillis()) = composeTestRule.setContent {
        TrashDialog(
            entries = entries,
            chosen = chosen,
            busy = busy,
            onChoose = { chosen = it },
            onRestore = { restored += it },
            onDeleteForever = { deleted += it },
            onEmpty = { emptied += it },
            onDismiss = {},
            now = now,
        )
    }

    private fun node(text: String) = composeTestRule.onNodeWithText(text)

    private fun tap(text: String) {
        node(text).performClick()
    }

    @Test
    fun restore_bringsBackTheChosenItemsOnly() {
        show()
        node("복원 (0)").assertIsNotEnabled()

        tap("one.txt")
        tap("two.txt")
        tap("three.txt")
        tap("two.txt")
        node("one.txt").assertIsOn()
        node("two.txt").assertIsOff()
        tap("복원 (2)")

        assertEquals(listOf(listOf("id-1", "id-3")), restored)
    }

    @Test
    fun chooseAll_choosesEveryItemAndThenNone() {
        show()
        tap("two.txt")

        tap("전체 선택")
        listOf("one.txt", "two.txt", "three.txt").forEach { node(it).assertIsOn() }
        node("복원 (3)").assertIsEnabled()

        tap("전체 해제")
        listOf("one.txt", "two.txt", "three.txt").forEach { node(it).assertIsOff() }
        node("복원 (0)").assertIsNotEnabled()
    }

    @Test
    fun permanentDelete_asksOnceWithTheCountAndKeepsTheChoiceWhenCancelled() {
        show()
        node("영구 삭제 (0)").assertIsNotEnabled()
        tap("one.txt")
        tap("three.txt")

        tap("영구 삭제 (2)")
        node("2개를 완전히 지웁니다. 되돌릴 수 없습니다.").assertIsDisplayed()
        tap("취소")
        assertEquals(emptyList<List<String>>(), deleted)

        tap("영구 삭제 (2)")
        tap("영구 삭제")
        assertEquals(listOf(listOf("id-1", "id-3")), deleted)
        node("one.txt").assertIsDisplayed()
    }

    @Test
    fun itemsThatLeaveTheList_leaveTheChoiceToo() {
        show()
        tap("전체 선택")

        entries = listOf(two)
        tap("복원 (1)")

        assertEquals(listOf(listOf("id-2")), restored)
    }

    @Test
    fun aQuestionAboutItemsThatAllLeft_doesNotComeBackForTheNextChoice() {
        show()
        tap("one.txt")
        tap("영구 삭제 (1)")

        entries = listOf(two)
        tap("two.txt")

        node("영구 삭제 (1)").assertIsEnabled()
        node("1개를 완전히 지웁니다. 되돌릴 수 없습니다.").assertDoesNotExist()
    }

    private fun assertNothingIsChosen() {
        entries.forEach { node(it.name).assertIsOff() }
        listOf("복원 (0)", "영구 삭제 (0)").forEach { node(it).assertIsNotEnabled() }
    }

    @Test
    fun anItemListedAgainAfterItsRestore_isNotChosen() {
        show()
        tap("one.txt")
        tap("복원 (1)")
        assertEquals(listOf(listOf("id-1")), restored)

        entries = listOf(two, three)
        composeTestRule.waitForIdle()
        entries = listOf(one, two, three)

        assertNothingIsChosen()
    }

    @Test
    fun anItemListedAgainAfterItsPermanentDelete_isNotChosen() {
        show()
        tap("one.txt")
        tap("영구 삭제 (1)")
        tap("영구 삭제")
        assertEquals(listOf(listOf("id-1")), deleted)

        entries = listOf(two, three)
        composeTestRule.waitForIdle()
        entries = listOf(one, two, three)

        assertNothingIsChosen()
    }

    @Test
    fun anItemListedAgainAfterTheTrashWasEmptied_isNotChosen() {
        show()
        tap("one.txt")
        tap("비우기")
        tap("비우기")
        assertEquals(listOf(entries.map { it.id }), emptied)

        entries = emptyList()
        composeTestRule.waitForIdle()
        entries = listOf(one)

        assertNothingIsChosen()
    }

    @Test
    fun whileWorkRuns_nothingCanBeChosenRestoredOrDeleted() {
        show()
        tap("one.txt")
        val controls = listOf("one.txt", "two.txt", "전체 선택", "복원 (1)", "영구 삭제 (1)", "비우기")

        busy = true
        controls.forEach { node(it).assertIsNotEnabled() }

        busy = false
        controls.forEach { node(it).assertIsEnabled() }

        tap("영구 삭제 (1)")
        busy = true
        node("영구 삭제").assertIsNotEnabled()
    }

    @Test
    fun saysHowLongTrashIsKept_withAndWithoutEntries() {
        show()

        node("휴지통의 항목은 7일 후 자동으로 지워집니다").assertIsDisplayed()
        entries = emptyList()
        node("휴지통의 항목은 7일 후 자동으로 지워집니다").assertIsDisplayed()
    }

    @Test
    fun emptyButton_asksAboutEveryItemWhateverIsChosen() {
        show()
        tap("one.txt")

        tap("비우기")
        assertEquals(emptyList<List<String>>(), emptied)
        node("3개를 완전히 지웁니다. 되돌릴 수 없습니다.").assertIsDisplayed()
        tap("취소")
        node("one.txt").assertIsDisplayed()

        tap("비우기")
        tap("비우기")

        assertEquals(listOf(entries.map { it.id }), emptied)
        assertEquals(emptyList<List<String>>(), deleted)
    }

    @Test
    fun anEmptyTrash_offersNothingToChooseOrRemove() {
        entries = emptyList()
        show()

        node("전체 선택").assertDoesNotExist()
        listOf("복원 (0)", "영구 삭제 (0)", "비우기").forEach { node(it).assertIsNotEnabled() }
    }

    @Test
    fun everyItem_saysWhereItWasItsSizeAndHowLongItIsKept() {
        val now = TimeUnit.DAYS.toMillis(100)
        entries = listOf(
            one.copy(deletedAtMillis = now - TimeUnit.HOURS.toMillis(3), sizeBytes = 3_200_000),
            two.copy(originalParent = Environment.getExternalStorageDirectory().path, deletedAtMillis = now - TimeUnit.DAYS.toMillis(2), sizeBytes = 0),
            three.copy(deletedAtMillis = now - TimeUnit.DAYS.toMillis(7) - 1, archiveOrigin = "/storage/books/book.zip"),
        )
        show(now)

        node("one · 3.2 MB · 7일 남음").assertIsDisplayed()
        node("내장 저장소 · 0 B · 5일 남음").assertIsDisplayed()
        node("book.zip · 오늘 지워짐").assertIsDisplayed()
    }
}
