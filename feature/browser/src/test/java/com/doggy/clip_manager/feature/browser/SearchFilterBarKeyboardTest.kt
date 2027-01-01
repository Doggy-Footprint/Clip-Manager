package com.doggy.clip_manager.feature.browser

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w800dp-h360dp-mdpi")
class SearchFilterBarKeyboardTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var view: View

    @Before
    fun showBar() {
        composeTestRule.setContent {
            view = LocalView.current
            SearchFilterBar(SearchFilters(), onFiltersChange = {}, compact = false)
        }
        composeTestRule.waitForIdle()
    }

    private fun showKeyboard(visible: Boolean) {
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.ime(), if (visible) Insets.of(0, 0, 0, 200) else Insets.NONE)
            .setVisible(WindowInsetsCompat.Type.ime(), visible)
            .build()
        composeTestRule.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(view, insets) }
        composeTestRule.waitForIdle()
    }

    @Test
    fun inALowWindow_theChipsMakeRoomWhileTheKeyboardIsOpen() {
        composeTestRule.onNodeWithText("문서").assertIsDisplayed()

        showKeyboard(true)
        composeTestRule.onNodeWithText("문서").assertDoesNotExist()

        showKeyboard(false)
        composeTestRule.onNodeWithText("문서").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w800dp-h640dp-mdpi")
    fun inATallerWindow_theChipsStayWhileTheKeyboardIsOpen() {
        showKeyboard(true)

        composeTestRule.onNodeWithText("문서").assertIsDisplayed()
    }
}
