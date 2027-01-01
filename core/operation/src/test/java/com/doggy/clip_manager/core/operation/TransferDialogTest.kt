package com.doggy.clip_manager.core.operation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.doggy.clip_manager.core.data.operation.TransferProgress
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TransferDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun showsWhatIsMovingAndHowFarThenCancels() {
        var cancelled = false
        composeRule.setContent {
            TransferDialog(TransferProgress(512L * 1024, 2L * 1024 * 1024, 1, 3, "clip.mp4"), TransferKind.MOVE, onCancel = { cancelled = true }, onHide = {})
        }

        composeRule.onNodeWithText("이동 중").assertIsDisplayed()
        composeRule.onNodeWithText("clip.mp4").assertIsDisplayed()
        composeRule.onNodeWithText("파일 1/3", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("취소").performClick()

        assertTrue(cancelled)
    }

    @Test
    fun saysItIsPreparingBeforeTheSourcesAreMeasured() {
        composeRule.setContent { TransferDialog(TransferProgress(), TransferKind.COPY, onCancel = {}, onHide = {}) }

        composeRule.onNodeWithText("복사 중").assertIsDisplayed()
        composeRule.onNodeWithText("준비 중…").assertIsDisplayed()
    }

    @Test
    fun countsFilesAloneWhenTheWorkHasNoBytes() {
        composeRule.setContent { TransferDialog(TransferProgress(filesDone = 1, filesTotal = 4, currentName = "b.jpg"), TransferKind.DELETE, onCancel = {}, onHide = {}) }

        composeRule.onNodeWithText("삭제 중").assertIsDisplayed()
        composeRule.onNodeWithText("파일 1/4").assertIsDisplayed()
        composeRule.onNodeWithText("취소").assertIsDisplayed()
    }

    @Test
    fun zipShowsItsBytesAndCancels() {
        var cancelled = false
        composeRule.setContent {
            TransferDialog(TransferProgress(512L * 1024, 2L * 1024 * 1024, 0, 1, "huge.bin"), TransferKind.ZIP, onCancel = { cancelled = true }, onHide = {})
        }

        composeRule.onNodeWithText("압축하는 중").assertIsDisplayed()
        composeRule.onNodeWithText("huge.bin").assertIsDisplayed()
        composeRule.onNodeWithText("숨기기").assertIsDisplayed()
        composeRule.onNodeWithText("취소").performClick()

        assertTrue(cancelled)
    }

    @Test
    fun offersOnlyToHideWorkThatCannotStopHalfway() {
        var hidden = false
        composeRule.setContent {
            TransferDialog(TransferProgress(currentName = "photo.jpg"), TransferKind.RESTORE, onCancel = {}, onHide = { hidden = true })
        }

        composeRule.onNodeWithText("복원 중").assertIsDisplayed()
        composeRule.onNodeWithText("photo.jpg").assertIsDisplayed()
        composeRule.onNodeWithText("취소").assertDoesNotExist()
        composeRule.onNodeWithText("숨기기").performClick()

        assertTrue(hidden)
    }

    @Test
    fun saysHowFastItIsAndHowLongItTakes() {
        val halfway = TransferProgress(bytesDone = 50, bytesTotal = 100, filesTotal = 1, currentName = "clip.mp4")
        composeRule.setContent { TransferDialog(halfway, TransferKind.COPY, onCancel = {}, onHide = {}, TransferPace(bytesPerSecond = 2_000_000, secondsLeft = 3_700)) }

        composeRule.onNodeWithText("/초 · 1시간 2분 남음", substring = true).assertIsDisplayed()
    }

    @Test
    fun hidesTheTimeLeftUntilTheTotalIsKnown() {
        composeRule.setContent { TransferDialog(TransferProgress(bytesDone = 50), TransferKind.ZIP, onCancel = {}, onHide = {}, TransferPace(2_000_000, secondsLeft = null)) }

        composeRule.onNodeWithText("/초", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("남음", substring = true).assertDoesNotExist()
    }

    @Test
    fun quickWorkShowsNoProgressAtAll() {
        var running by mutableStateOf(true)
        var shown = false
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { shown = rememberLongEnoughToShow(running) || shown }

        composeRule.mainClock.advanceTimeBy(SHOW_AFTER_MILLIS / 2)
        Snapshot.withMutableSnapshot { running = false }
        composeRule.mainClock.advanceTimeBy(SHOW_AFTER_MILLIS * 2)
        assertFalse(shown)

        Snapshot.withMutableSnapshot { running = true }
        composeRule.mainClock.advanceTimeBy(SHOW_AFTER_MILLIS * 2)
        assertTrue(shown)
    }

    @Test
    fun namesAnExtractionAsOne() {
        composeRule.setContent { TransferDialog(TransferProgress(0L, 10L, 0, 1, "page.png"), TransferKind.EXTRACT, onCancel = {}, onHide = {}) }

        composeRule.onNodeWithText("압축 푸는 중").assertIsDisplayed()
        composeRule.onNodeWithText("page.png").assertIsDisplayed()
    }
}
