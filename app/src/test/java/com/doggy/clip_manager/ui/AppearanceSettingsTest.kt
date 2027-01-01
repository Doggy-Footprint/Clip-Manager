package com.doggy.clip_manager.ui

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.model.ThemeMode
import com.doggy.clip_manager.core.model.ViewerBackground
import com.doggy.clip_manager.core.testing.repository.TestAppSettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w384dp-h854dp-mdpi")
class AppearanceSettingsTest {

    @get:Rule
    val compose = createComposeRule()

    private val stored = TestAppSettingsRepository()

    private fun show() {
        val settings = AppSettingsViewModel(stored)
        compose.setContent { Box(Modifier.width(280.dp)) { AppearanceSettings(settings) } }
    }

    private fun selectedLabels(): List<String> = compose.onAllNodes(isSelectable() and isSelected()).fetchSemanticsNodes()
        .map { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text } }

    @Test
    fun storedChoices_areTheOnesSelected() {
        stored.themeMode.value = ThemeMode.LIGHT
        stored.viewerBackground.value = ViewerBackground.COOL_SLATE

        show()

        assertEquals(listOf("밝게", "쿨 슬레이트"), selectedLabels())
    }

    @Test
    fun everyTheme_canBeChosenOnANarrowScreen() {
        show()

        val chosen = listOf("어둡게", "밝게", "시스템 설정").map { label ->
            compose.onNodeWithText(label).assertIsDisplayed().performClick()
            compose.onNodeWithText(label).assertIsSelected()
            stored.themeMode.value
        }

        assertEquals(listOf(ThemeMode.DARK, ThemeMode.LIGHT, ThemeMode.SYSTEM), chosen)
    }

    @Test
    fun everyViewerBackground_canBeChosenOnANarrowScreen() {
        show()

        val chosen = listOf("미디엄 그레이", "웜 세피아", "쿨 슬레이트", "소프트 라이트", "순수 블랙", "다크 차콜").map { label ->
            compose.onNodeWithText(label).assertIsDisplayed().performClick()
            compose.onNodeWithText(label).assertIsSelected()
            stored.viewerBackground.value
        }

        assertEquals(ViewerBackground.entries.drop(1) + ViewerBackground.entries.first(), chosen)
    }
}
