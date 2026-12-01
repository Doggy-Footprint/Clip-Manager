package com.doggy.clip_manager.ui

import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.R
import com.doggy.clip_manager.ui.fakes.FakeTabExtension
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TabLayerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun extensionLabelDisplayed_andClickReportsExtensionKey_c8() {
        val extension = FakeTabExtension(id = "ext-a", order = 0, labelText = "ExtA")
        var received: TabKey? = null

        composeTestRule.setContent {
            TabLayer(
                selected = TabKey.Tab("files"),
                onSelect = { received = it },
                tabs = listOf(extension),
                actions = emptyList(),
                compact = false,
            )
        }

        composeTestRule.onNodeWithText("ExtA", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("ExtA", useUnmergedTree = true).performClick()

        assertEquals(TabKey.Tab("ext-a"), received)
    }

    @Test
    fun clickSettingsItem_reportsSettingsKey_c9() {
        var received: TabKey? = null

        composeTestRule.setContent {
            TabLayer(
                selected = TabKey.Tab("files"),
                onSelect = { received = it },
                tabs = emptyList(),
                actions = emptyList(),
                compact = false,
            )
        }

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val settingsLabel = context.getString(R.string.tab_settings)

        composeTestRule.onNodeWithText(settingsLabel, useUnmergedTree = true).performClick()

        assertEquals(TabKey.Settings, received)
    }

    @Test
    fun tabs_keepTheirOrder_aboveTheSettingsItem() {
        val first = FakeTabExtension(id = "files", order = 0, labelText = "Files")
        val second = FakeTabExtension(id = "ext-a", order = 1, labelText = "ExtA")

        composeTestRule.setContent {
            TabLayer(
                selected = TabKey.Tab("files"),
                onSelect = {},
                tabs = listOf(first, second),
                actions = emptyList(),
                compact = false,
                modifier = Modifier.requiredHeight(2000.dp),
            )
        }

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val afterDividerLabel = context.getString(R.string.tab_settings)

        val firstTop =
            composeTestRule.onNodeWithText("Files", useUnmergedTree = true)
                .fetchSemanticsNode().positionInRoot.y
        val secondTop =
            composeTestRule.onNodeWithText("ExtA", useUnmergedTree = true)
                .fetchSemanticsNode().positionInRoot.y
        val afterDividerTop =
            composeTestRule.onNodeWithText(afterDividerLabel, useUnmergedTree = true)
                .fetchSemanticsNode().positionInRoot.y

        assertTrue("first tab ($firstTop) should be above the second ($secondTop)", firstTop < secondTop)
        assertTrue(
            "second tab ($secondTop) should be above the item after the divider ($afterDividerTop)",
            secondTop < afterDividerTop,
        )
    }

    @Test
    fun settingsSelected_settingsItemIsSelected_f2() {
        composeTestRule.setContent {
            TabLayer(
                selected = TabKey.Settings,
                onSelect = {},
                tabs = emptyList(),
                actions = emptyList(),
                compact = false,
            )
        }

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val settingsLabel = context.getString(R.string.tab_settings)

        composeTestRule
            .onNode(hasText(settingsLabel) and isSelectable())
            .assertIsSelected()
    }

    @Test
    fun builtInSelected_settingsItemIsNotSelected_f2() {
        composeTestRule.setContent {
            TabLayer(
                selected = TabKey.Tab("files"),
                onSelect = {},
                tabs = emptyList(),
                actions = emptyList(),
                compact = false,
            )
        }

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val settingsLabel = context.getString(R.string.tab_settings)

        composeTestRule
            .onNode(hasText(settingsLabel) and isSelectable())
            .assertIsNotSelected()
    }
}
