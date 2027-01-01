package com.doggy.clip_manager.core.operation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.doggy.clip_manager.core.data.operation.TransferProgress
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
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
        composeRule.onNodeWithText("백그라운드에서 계속").assertDoesNotExist()
        composeRule.onNodeWithText("취소").performClick()

        assertTrue(cancelled)
    }

    @Test
    fun offersToKeepGoingInTheBackgroundForWorkThatCannotStopHalfway() {
        var hidden = false
        composeRule.setContent {
            TransferDialog(TransferProgress(currentName = "photo.jpg"), TransferKind.RESTORE, onCancel = {}, onHide = { hidden = true })
        }

        composeRule.onNodeWithText("복원 중").assertIsDisplayed()
        composeRule.onNodeWithText("photo.jpg").assertIsDisplayed()
        composeRule.onNodeWithText("취소").assertDoesNotExist()
        composeRule.onNodeWithText("백그라운드에서 계속").performClick()

        assertTrue(hidden)
    }

    @Test
    fun hiddenProgress_staysHiddenWhileItsJobRuns_andTheNextJobShowsAgain() {
        var progress by mutableStateOf<TransferProgress?>(TransferProgress(currentName = "photo.jpg"))
        composeRule.setContent { TransferProgressHost(progress, TransferKind.RESTORE, onCancel = {}) }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onNodeWithText("백그라운드에서 계속").performClick()

        progress = TransferProgress(currentName = "photo.jpg", filesDone = 1)
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onNodeWithText("복원 중").assertDoesNotExist()

        progress = null
        composeRule.waitForIdle()
        progress = TransferProgress(currentName = "more.jpg")
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitRunningMain(TIMEOUT_MS) { composeRule.onAllNodesWithText("more.jpg").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithText("백그라운드에서 계속").assertExists()
    }

    @Test
    fun namesAnExtractionAsOne() {
        composeRule.setContent { TransferDialog(TransferProgress(0L, 10L, 0, 1, "page.png"), TransferKind.EXTRACT, onCancel = {}, onHide = {}) }

        composeRule.onNodeWithText("압축 푸는 중").assertIsDisplayed()
        composeRule.onNodeWithText("page.png").assertIsDisplayed()
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
