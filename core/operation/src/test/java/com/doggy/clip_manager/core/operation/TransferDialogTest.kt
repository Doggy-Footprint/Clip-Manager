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
            TransferDialog(TransferProgress(512L * 1024, 2L * 1024 * 1024, 1, 3, "clip.mp4"), move = true, onCancel = { cancelled = true })
        }

        composeRule.onNodeWithText("이동 중").assertIsDisplayed()
        composeRule.onNodeWithText("clip.mp4").assertIsDisplayed()
        composeRule.onNodeWithText("파일 1/3", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("취소").performClick()

        assertTrue(cancelled)
    }

    @Test
    fun saysItIsPreparingBeforeTheSourcesAreMeasured() {
        composeRule.setContent { TransferDialog(TransferProgress(), move = false, onCancel = {}) }

        composeRule.onNodeWithText("복사 중").assertIsDisplayed()
        composeRule.onNodeWithText("준비 중…").assertIsDisplayed()
    }
}
