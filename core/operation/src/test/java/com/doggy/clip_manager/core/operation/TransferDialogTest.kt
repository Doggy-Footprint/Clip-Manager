package com.doggy.clip_manager.core.operation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.doggy.clip_manager.core.data.operation.TransferProgress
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
            TransferDialog(TransferProgress(512L * 1024, 2L * 1024 * 1024, 1, 3, "clip.mp4"), TransferKind.MOVE, onCancel = { cancelled = true })
        }

        composeRule.onNodeWithText("이동 중").assertIsDisplayed()
        composeRule.onNodeWithText("clip.mp4").assertIsDisplayed()
        composeRule.onNodeWithText("파일 1/3", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("취소").performClick()

        assertTrue(cancelled)
    }

    @Test
    fun saysItIsPreparingBeforeTheSourcesAreMeasured() {
        composeRule.setContent { TransferDialog(TransferProgress(), TransferKind.COPY, onCancel = {}) }

        composeRule.onNodeWithText("복사 중").assertIsDisplayed()
        composeRule.onNodeWithText("준비 중…").assertIsDisplayed()
    }

    @Test
    fun countsFilesAloneWhenTheWorkHasNoBytes() {
        composeRule.setContent { TransferDialog(TransferProgress(filesDone = 1, filesTotal = 4, currentName = "b.jpg"), TransferKind.DELETE, onCancel = {}) }

        composeRule.onNodeWithText("삭제 중").assertIsDisplayed()
        composeRule.onNodeWithText("파일 1/4").assertIsDisplayed()
        composeRule.onNodeWithText("취소").assertIsDisplayed()
    }

    @Test
    fun offersNoCancelForWorkThatCannotStopHalfway() {
        composeRule.setContent { TransferDialog(TransferProgress(currentName = "photos.zip"), TransferKind.ZIP, onCancel = null) }

        composeRule.onNodeWithText("압축하는 중").assertIsDisplayed()
        composeRule.onNodeWithText("photos.zip").assertIsDisplayed()
        composeRule.onNodeWithText("취소").assertDoesNotExist()
    }

    @Test
    fun namesAnExtractionAsOne() {
        composeRule.setContent { TransferDialog(TransferProgress(0L, 10L, 0, 1, "page.png"), TransferKind.EXTRACT, onCancel = {}) }

        composeRule.onNodeWithText("압축 푸는 중").assertIsDisplayed()
        composeRule.onNodeWithText("page.png").assertIsDisplayed()
    }
}
