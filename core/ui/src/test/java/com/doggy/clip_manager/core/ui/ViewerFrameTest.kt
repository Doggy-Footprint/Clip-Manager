package com.doggy.clip_manager.core.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ViewerFrameTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private fun pressBack() {
        composeTestRule.runOnUiThread { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()
    }

    @Test
    fun back_closesTheFrame() {
        var closed = 0
        composeTestRule.setContent {
            ViewerFrame(ViewerState.Ready(Unit), onClose = { closed++ }) {}
        }

        pressBack()

        assertEquals(1, closed)
    }

    @Test
    fun back_closesTheFrameBeforeAnEarlierHandler_andReachesThatHandlerAfterClose() {
        var overlayOpen by mutableStateOf(false)
        var browserBacks = 0
        composeTestRule.setContent {
            BackHandler { browserBacks++ }
            if (overlayOpen) ViewerFrame(ViewerState.Ready(Unit), onClose = { overlayOpen = false }) {}
        }
        pressBack()
        assertEquals(1, browserBacks)

        overlayOpen = true
        composeTestRule.waitForIdle()
        pressBack()
        assertEquals(false, overlayOpen)
        assertEquals(1, browserBacks)

        pressBack()
        assertEquals(2, browserBacks)
    }

    @Test
    fun closeControl_sitsAboveTheContent() {
        composeTestRule.setContent {
            ViewerFrame(ViewerState.Ready(Unit), onClose = {}) { Box(Modifier.fillMaxSize().testTag("content")) }
        }

        val close = composeTestRule.onNode(hasContentDescription("뒤로")).getUnclippedBoundsInRoot()
        val content = composeTestRule.onNodeWithTag("content").getUnclippedBoundsInRoot()
        assertTrue("content $content starts under close $close", content.top >= close.bottom)
    }

    @Test
    fun closeBar_showsTheTitle() {
        composeTestRule.setContent {
            ViewerFrame(ViewerState.Ready(Unit), onClose = {}, title = "notes.txt") {}
        }

        composeTestRule.onNodeWithText("notes.txt").assertExists()
    }

    @Test
    fun closeBar_carriesTheViewersActions() {
        var pressed = 0
        composeTestRule.setContent {
            ViewerFrame(ViewerState.Ready(Unit), onClose = {}, title = "photo.jpg", actions = {
                IconButton(onClick = { pressed++ }) { Text("info") }
            }) {}
        }

        composeTestRule.onNodeWithText("info").performClick()

        assertEquals(1, pressed)
    }

    @Test
    fun immersive_readyContentFillsTheFrameWithoutABar_andBackStillCloses() {
        var closed = 0
        composeTestRule.setContent {
            ViewerFrame(ViewerState.Ready(Unit), onClose = { closed++ }, title = "book.cbz", immersive = true) {
                Box(Modifier.fillMaxSize().testTag("content"))
            }
        }

        composeTestRule.onNode(hasContentDescription("뒤로")).assertDoesNotExist()
        assertEquals(
            composeTestRule.onRoot().getUnclippedBoundsInRoot(),
            composeTestRule.onNodeWithTag("content").getUnclippedBoundsInRoot(),
        )
        pressBack()
        assertEquals(1, closed)
    }

    @Test
    fun immersive_failedStateStillShowsACloseControl() {
        var closed = 0
        composeTestRule.setContent {
            ViewerFrame<Unit>(ViewerState.Failed("broken"), onClose = { closed++ }, immersive = true) {}
        }

        composeTestRule.onNodeWithText("broken").assertExists()
        composeTestRule.onNode(hasContentDescription("뒤로")).performClick()
        assertEquals(1, closed)
    }
}
