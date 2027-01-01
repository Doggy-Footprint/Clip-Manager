package com.doggy.clip_manager.core.operation

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.StateRestorationTester
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.data.operation.NameChange
import com.doggy.clip_manager.core.testing.compose.assertAboveKeyboard
import com.doggy.clip_manager.core.testing.compose.showKeyboardUnderDialog
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val TAKEN = "같은 이름의 항목이 이미 있습니다"
private const val HINT = "비워 두면 시간으로 표시합니다"
private val KEYBOARD = 300.dp

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h731dp-port-mdpi")
class NameDialogTest {
    @get:Rule
    val compose = createComposeRule()

    private val submitted = mutableListOf<String>()
    private var dismissals = 0
    private var answer: suspend () -> Int? = { null }

    @Composable
    private fun Dialog() = NameDialog(
        title = "이름 바꾸기",
        initial = TextFieldValue("clip.mp4", TextRange(0, 4)),
        onSubmit = {
            submitted += it
            answer()
        },
        onDismiss = { dismissals++ },
        hint = HINT,
    )

    private fun field() = compose.onNodeWithTag(NAME_FIELD_TAG)

    @Test
    fun typingAtOnce_replacesTheSelectedStem_andTheDoneKeySubmitsIt() {
        compose.setContent { Dialog() }

        field().assertIsFocused().performTextInput("여행")
        field().performImeAction()
        compose.waitForIdle()

        assertEquals(listOf("여행.mp4") to 1, submitted to dismissals)
    }

    @Test
    fun aRefusedName_staysOpenWithTheReason_untilTheNameChanges() {
        answer = { R.string.core_operation_name_taken }
        compose.setContent { Dialog() }
        compose.onNodeWithText(HINT).assertIsDisplayed()

        compose.onNodeWithText("확인").performClick()
        compose.onNodeWithText(TAKEN).assertIsDisplayed()
        compose.onNodeWithText(HINT).assertDoesNotExist()

        field().performTextReplacement("b.mp4")
        compose.onNodeWithText(TAKEN).assertDoesNotExist()
        compose.onNodeWithText(HINT).assertIsDisplayed()
        assertEquals(0, dismissals)
    }

    @Test
    fun aSecondSubmitWhileTheFirstRuns_isIgnored() {
        val first = CompletableDeferred<Int?>()
        answer = { first.await() }
        compose.setContent { Dialog() }

        field().performImeAction()
        compose.onNodeWithText("확인").assertIsNotEnabled()
        field().performImeAction()
        first.complete(null)
        compose.waitForIdle()

        assertEquals(listOf("clip.mp4") to 1, submitted to dismissals)
    }

    @Test
    fun theTypedNameAndItsRefusal_surviveRecreation() {
        answer = { R.string.core_operation_name_taken }
        val restoration = StateRestorationTester(compose)
        restoration.setContent { Dialog() }
        field().performTextReplacement("b.mp4")
        field().performImeAction()
        compose.waitForIdle()

        restoration.emulateSavedInstanceStateRestore()

        field().assert(hasText("b.mp4"))
        compose.onNodeWithText(TAKEN).assertIsDisplayed()
    }

    @Test
    fun theFieldAndButtons_stayAboveTheKeyboard() {
        compose.setContent { Dialog() }

        compose.showKeyboardUnderDialog(KEYBOARD)

        compose.assertAboveKeyboard(field().assertIsDisplayed(), KEYBOARD)
        listOf("확인", "취소").forEach { compose.assertAboveKeyboard(compose.onNodeWithText(it).assertIsDisplayed(), KEYBOARD) }
    }

    @Test
    fun zipNameDialog_saysWhereTheZipGoes_andWhyItWasNotMade() {
        compose.setContent { ZipNameDialog(File("/storage/emulated/0/여행"), "사진.zip", onSubmit = { NameChange.Failed }, onDismiss = { dismissals++ }) }
        compose.onNodeWithText("/storage/emulated/0/여행에 저장됩니다").assertIsDisplayed()

        field().performTextInput("바다")
        field().assert(hasText("바다.zip"))
        compose.onNodeWithText("만들기").performClick()

        compose.onNodeWithText("ZIP 파일을 만들지 못했습니다").assertIsDisplayed()
        assertEquals(0, dismissals)
    }
}
