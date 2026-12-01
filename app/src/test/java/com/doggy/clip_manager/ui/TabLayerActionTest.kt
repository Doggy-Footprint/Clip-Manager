package com.doggy.clip_manager.ui

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.doggy.clip_manager.ui.fakes.FakeRailAction
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A rail action sits directly above 설정, and clicking it runs the action. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TabLayerActionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun railAction_isPositionedAboveSettings() {
        composeTestRule.setContent {
            TabLayer(
                selected = TabKey.Tab("files"),
                onSelect = {},
                tabs = emptyList(),
                actions = listOf(FakeRailAction(id = "trash", order = 0, labelText = "휴지통")),
                compact = false,
            )
        }

        val actionTop = composeTestRule.onNodeWithText("휴지통").getBoundsInRoot().top
        val settingsTop = composeTestRule.onNodeWithText("설정").getBoundsInRoot().top

        assertTrue("the action must sit above (smaller top offset than) settings", actionTop < settingsTop)
    }

    @Test
    fun railAction_clickRunsTheAction() {
        var clicked = false
        composeTestRule.setContent {
            TabLayer(
                selected = TabKey.Tab("files"),
                onSelect = {},
                tabs = emptyList(),
                actions = listOf(FakeRailAction(id = "trash", order = 0, labelText = "휴지통", onClick = { clicked = true })),
                compact = false,
            )
        }

        composeTestRule.onNodeWithText("휴지통").performClick()

        assertTrue(clicked)
    }
}
