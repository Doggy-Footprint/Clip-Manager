package com.doggy.clip_manager.ui

import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isSelectable
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.ui.fakes.FakeRailAction
import com.doggy.clip_manager.ui.fakes.FakeTabExtension
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val PHONE_ON_ITS_SIDE = 336.dp
private val TALL = 640.dp
private val SMALLEST_TOUCH_TARGET = 48.dp

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w800dp-h700dp-xhdpi")
class TabLayerShortWindowTest {

    @get:Rule
    val compose = createComposeRule()

    private var selected by mutableStateOf<TabKey>(TabKey.Tab("tab1"))
    private var height by mutableStateOf(PHONE_ON_ITS_SIDE)
    private val tabs = (1..6).map { FakeTabExtension(id = "tab$it", order = it, labelText = "Tab $it") }

    private fun show() = compose.setContent {
        TabLayer(
            selected = selected,
            onSelect = { selected = it },
            tabs = tabs,
            actions = listOf(FakeRailAction(id = "trash", order = 0, labelText = "휴지통")),
            compact = true,
            modifier = Modifier.requiredHeight(height),
        )
    }

    private fun item(label: String): SemanticsNodeInteraction =
        compose.onNode(isSelectable() and (hasContentDescription(label) or hasAnyDescendant(hasContentDescription(label))))

    @Test
    fun trashAndSettings_keepTheirFullSizeBelowManyTabs() {
        show()

        listOf("휴지통", "설정").forEach { item(it).assertIsDisplayed().assertHeightIsAtLeast(SMALLEST_TOUCH_TARGET) }
        item("설정").performClick()

        assertEquals(TabKey.Settings, selected)
    }

    @Test
    fun tabThatDoesNotFit_isReachedByScrollingAndKeepsItsFullSize() {
        show()

        item("Tab 6").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(SMALLEST_TOUCH_TARGET).performClick()

        assertEquals(TabKey.Tab("tab6"), selected)
    }

    @Test
    fun selectedTab_isInSightWhenTheAppStartsOnIt() {
        selected = TabKey.Tab("tab6")

        show()

        assertInSight("Tab 6")
    }

    @Test
    fun selectedTab_staysInSightWhenTheWindowGetsShorter() {
        height = TALL
        selected = TabKey.Tab("tab6")
        show()
        assertInSight("Tab 6")

        height = PHONE_ON_ITS_SIDE

        assertInSight("Tab 6")
    }

    private fun assertInSight(label: String) {
        compose.waitForIdle()
        val tab = item(label).assertIsDisplayed().assertHeightIsAtLeast(SMALLEST_TOUCH_TARGET).getUnclippedBoundsInRoot()
        val trash = item("휴지통").getUnclippedBoundsInRoot()
        assertTrue("$label ends at ${tab.bottom}, below the trash at ${trash.top}", tab.bottom <= trash.top)
    }
}
