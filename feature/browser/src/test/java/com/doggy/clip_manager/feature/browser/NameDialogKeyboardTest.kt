package com.doggy.clip_manager.feature.browser

import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.compose.ui.platform.LocalView
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import com.doggy.clip_manager.core.data.operation.NameChange
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NameDialogKeyboardTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun View.textEditors(): List<View> =
        listOf(this).filter { it.onCheckIsTextEditor() } +
            ((this as? ViewGroup)?.let { group -> (0 until group.childCount).flatMap { group.getChildAt(it).textEditors() } }.orEmpty())

    private fun inputTypeOf(root: View): Int {
        val info = EditorInfo()
        composeTestRule.runOnUiThread { root.textEditors().single().onCreateInputConnection(info) }
        return info.inputType
    }

    private fun assertPlainTextKeyboard(inputType: Int) {
        val keyboardChanges = InputType.TYPE_TEXT_FLAG_AUTO_CORRECT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
            InputType.TYPE_TEXT_FLAG_CAP_WORDS or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        assertEquals(
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_NORMAL,
            inputType and (InputType.TYPE_MASK_CLASS or InputType.TYPE_MASK_VARIATION),
        )
        assertEquals(0, inputType and keyboardChanges)
    }

    @Test
    fun nameField_asksForAPlainTextKeyboardWithoutAutocorrectOrCapitals() {
        composeTestRule.setContent {
            NameDialog(NameRequest.NewFolder(File("/storage/emulated/0")), onSubmit = { NameChange.Failed }, onDismiss = {})
        }
        composeTestRule.waitForIdle()

        assertPlainTextKeyboard(inputTypeOf(requireNotNull(ShadowDialog.getLatestDialog().window).decorView))
    }

    @Test
    fun searchField_asksForAPlainTextKeyboardWithoutAutocorrectOrCapitals() {
        lateinit var root: View
        composeTestRule.setContent {
            root = LocalView.current
            SearchField(query = "", onQueryChange = {}, onClose = {})
        }
        composeTestRule.waitForIdle()

        assertPlainTextKeyboard(inputTypeOf(root.rootView))
    }
}
