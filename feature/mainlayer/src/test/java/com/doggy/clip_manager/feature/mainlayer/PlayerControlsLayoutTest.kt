package com.doggy.clip_manager.feature.mainlayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * V11 (F11, Q5) layout evidence: on narrow portrait phones and on the tablet, every described clickable control
 * (previous/replay5/play/forward5/next/history back/history forward/fullscreen and the top bar buttons) is
 * displayed inside the root and no two controls overlap; history back sits to the right of Next.
 * The existing control strings are not known to the tests, so controls are collected generically as
 * nodes with a click action and a content description (disabled ones included), and the row of the
 * history-back button is compared against them. Fullscreen is excluded from the "left of back" rule by the
 * "전체" substring heuristic (assumed resource wording).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi")
class PlayerControlsLayoutTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val described = hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)

    private class Control(val desc: String, val bounds: Rect)

    private fun controls(): List<Control> =
        rule.onAllNodes(described, useUnmergedTree = false).fetchSemanticsNodes().map {
            Control(it.config[SemanticsProperties.ContentDescription].joinToString(), it.boundsInRoot)
        }

    private fun check() {
        rule.setPlayer(harnessBaseState.copy(canSeekBack = true, canSeekForward = true), Calls())
        rule.waitForIdle()

        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        val all = controls()
        val count = rule.onAllNodes(described).fetchSemanticsNodes().size
        for (i in 0 until count) rule.onAllNodes(described)[i].assertIsDisplayed()
        for (c in all) {
            assertTrue("'${c.desc}' ${c.bounds} outside root $root",
                c.bounds.left >= root.left && c.bounds.top >= root.top &&
                    c.bounds.right <= root.right && c.bounds.bottom <= root.bottom)
        }
        for (i in all.indices) for (j in i + 1 until all.size) {
            assertTrue(
                "'${all[i].desc}' ${all[i].bounds} overlaps '${all[j].desc}' ${all[j].bounds}",
                !all[i].bounds.overlaps(all[j].bounds),
            )
        }

        val back = all.single { it.desc == Desc.SEEK_BACK }.bounds
        val forward = all.single { it.desc == Desc.SEEK_FORWARD }.bounds
        assertTrue("history back must be left of history forward", back.right <= forward.left)
        val row = all.filter { c ->
            c.desc != Desc.SEEK_BACK && c.desc != Desc.SEEK_FORWARD && !c.desc.contains("전체") &&
                c.bounds.top < back.bottom && c.bounds.bottom > back.top
        }
        assertTrue("expected prev/replay5/play/forward5/next in the same row as history back, got ${row.map { it.desc }}", row.size >= 5)
        for (c in row) {
            assertTrue("history back must be right of '${c.desc}'", back.left >= c.bounds.right)
        }
        assertEquals(1, all.count { it.desc == Desc.SEEK_BACK })
    }

    @Test
    fun controls_V11_F11_tablet_displayedNonOverlappingAndHistoryRightOfNext() = check()

    @Config(sdk = [35], qualifiers = "w411dp-h891dp-port-420dpi")
    @Test
    fun controls_V11_F11_phonePortrait411_displayedNonOverlappingAndHistoryRightOfNext() = check()

    @Config(sdk = [35], qualifiers = "w360dp-h640dp-port-480dpi")
    @Test
    fun controls_V11_F11_phonePortrait360_displayedNonOverlappingAndHistoryRightOfNext() = check()
}
