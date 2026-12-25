package com.doggy.clip_manager.core.testing.compose

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.junit.Assert.assertTrue
import org.robolectric.shadows.ShadowDialog

fun ComposeTestRule.showKeyboardUnderDialog(height: Dp) {
    runOnUiThread {
        val decor = checkNotNull(ShadowDialog.getLatestDialog().window) { "the dialog has no window" }.decorView
        val keyboard = Insets.of(0, 0, 0, (height.value * decor.resources.displayMetrics.density).toInt())
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.ime(), keyboard)
            .setVisible(WindowInsetsCompat.Type.ime(), true)
            .build()
        ViewCompat.setOnApplyWindowInsetsListener(decor) { _, _ -> insets }
        ViewCompat.dispatchApplyWindowInsets(decor, insets)
    }
    waitForIdle()
}

fun ComposeTestRule.assertAboveKeyboard(node: SemanticsNodeInteraction, height: Dp) {
    val screen = runOnUiThread { ShadowDialog.getLatestDialog().context.resources.configuration.screenHeightDp.dp }
    val dialog = onNode(isDialog()).getUnclippedBoundsInRoot()
    val bounds = node.getUnclippedBoundsInRoot()
    assertTrue("$bounds is not in the dialog $dialog", bounds.bottom <= dialog.bottom)
    assertTrue("$bounds reaches below ${screen - height}, where the keyboard starts", bounds.bottom <= screen - height)
}
