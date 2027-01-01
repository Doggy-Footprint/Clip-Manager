package com.doggy.clip_manager.ui

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.doggy.clip_manager.ui.fakes.FakeSettingsSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun sections_renderInTheGivenOrder() {
        val s1 = FakeSettingsSection(id = "s1", order = 1, titleText = "S1")
        val s2 = FakeSettingsSection(id = "s2", order = 2, titleText = "S2")

        composeTestRule.setContent {
            SettingsScreen(sections = listOf(s1, s2))
        }

        val s1Top = composeTestRule.onNodeWithText("S1", useUnmergedTree = true).getBoundsInRoot().top
        val s2Top = composeTestRule.onNodeWithText("S2", useUnmergedTree = true).getBoundsInRoot().top

        assertTrue("S1 ($s1Top) should be above S2 ($s2Top)", s1Top < s2Top)
    }

    @Test
    fun scrollToSectionId_bringsSectionIntoView_andReportsDone() {
        val sections = (1..30).map { FakeSettingsSection(id = "s$it", order = it, titleText = "S$it") }
        var done = 0

        composeTestRule.setContent {
            SettingsScreen(
                sections = sections,
                modifier = Modifier.height(200.dp),
                scrollToSectionId = "s30",
                onScrolledToSection = { done++ },
            )
        }

        composeTestRule.onNodeWithText("S30", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(1, done)
    }

    @Test
    fun scrollToUnknownSectionId_stillReportsDone() {
        var done = 0

        composeTestRule.setContent {
            SettingsScreen(
                sections = listOf(FakeSettingsSection(id = "s1", order = 1)),
                scrollToSectionId = "missing",
                onScrolledToSection = { done++ },
            )
        }

        composeTestRule.waitForIdle()
        assertEquals(1, done)
    }

    @Test
    fun blankSectionTitle_drawsNoHeading() {
        composeTestRule.setContent {
            SettingsScreen(sections = listOf(FakeSettingsSection(id = "debug", order = 0, titleText = "")))
        }

        composeTestRule.onNodeWithText("content-debug").assertExists()
        composeTestRule.onAllNodesWithText("").assertCountEquals(0)
    }
}
