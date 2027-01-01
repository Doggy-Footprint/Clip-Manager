package com.doggy.clip_manager.core.designsystem

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.test.assertIsDisplayed
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.designsystem.component.KeyboardSafeDialog
import com.doggy.clip_manager.core.testing.compose.assertAboveKeyboard
import com.doggy.clip_manager.core.testing.compose.showKeyboardUnderDialog
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val KEYBOARD = 300.dp

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h731dp-port-mdpi")
class KeyboardSafeDialogTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var applied = 0

    private fun show(rows: Int) = compose.setContent {
        KeyboardSafeDialog(
            onDismissRequest = {},
            title = { Text("Rename") },
            text = {
                Column {
                    OutlinedTextField(value = "file", onValueChange = {})
                    LazyColumn { items(rows) { Text("row $it") } }
                }
            },
            confirmButton = { TextButton(onClick = { applied++ }) { Text("Apply") } },
            dismissButton = { TextButton(onClick = {}) { Text("Cancel") } },
        )
    }

    @Test
    fun buttonsOfALongDialog_stayAboveTheKeyboardAndWork() {
        show(rows = 100)

        compose.showKeyboardUnderDialog(KEYBOARD)

        listOf("Apply", "Cancel").forEach { compose.assertAboveKeyboard(compose.onNodeWithText(it).assertIsDisplayed(), KEYBOARD) }
        compose.onNodeWithText("Apply").performClick()
        assertEquals(1, applied)
    }

    @Test
    fun longDialog_showsItsFirstRowsAboveTheKeyboard() {
        show(rows = 100)

        compose.showKeyboardUnderDialog(KEYBOARD)

        compose.assertAboveKeyboard(compose.onNodeWithText("row 0").assertIsDisplayed(), KEYBOARD)
    }
}
