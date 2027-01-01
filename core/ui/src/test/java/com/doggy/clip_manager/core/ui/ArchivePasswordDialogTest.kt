package com.doggy.clip_manager.core.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArchivePasswordDialogTest {
    @get:Rule
    val compose = createComposeRule()

    private var wrong by mutableStateOf(false)
    private val submitted = mutableListOf<String>()
    private var dismissals = 0

    private fun show() = compose.setContent {
        ArchivePasswordDialog(wrong, onSubmit = { submitted += String(it) }, onDismiss = { dismissals++ })
    }

    private fun field() = compose.onNode(hasSetTextAction())

    @Test
    fun theKeyboardsDoneKey_submitsLikeTheButton() {
        show()
        field().performTextInput("비밀1")

        field().performImeAction()
        compose.onNodeWithText("확인").performClick()

        assertEquals(listOf("비밀1", "비밀1"), submitted)
    }

    @Test
    fun aWrongPassword_isSaidAndStaysInTheFieldToBeCorrected() {
        show()
        field().performTextInput("secre")
        compose.onNodeWithText("암호가 올바르지 않습니다").assertDoesNotExist()

        wrong = true
        compose.onNodeWithText("암호가 올바르지 않습니다").assertIsDisplayed()
        field().performTextInput("t")
        field().performImeAction()

        assertEquals(listOf("secret"), submitted)
    }

    @Test
    fun cancel_dismissesWithoutSubmitting() {
        show()

        compose.onNodeWithText("취소").performClick()

        assertEquals(1, dismissals)
        assertEquals(emptyList<String>(), submitted)
    }
}
