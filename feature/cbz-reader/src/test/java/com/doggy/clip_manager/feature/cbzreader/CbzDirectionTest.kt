package com.doggy.clip_manager.feature.cbzreader

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalTestApi::class)
class CbzDirectionTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>(effectContext = StandardTestDispatcher())

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val reader = CbzReaderRobot(composeTestRule)

    private val changes = mutableListOf<CbzDirection>()

    private fun show(pageCount: Int, direction: CbzDirection) = reader.show(pageCount) { count, load ->
        CbzReader(
            title = "book",
            pageCount = count,
            loadPage = load,
            onClose = {},
            modifier = Modifier.fillMaxSize(),
            initialDirection = direction,
            onDirectionChange = { changes += it },
        )
    }

    private fun toggle() = composeTestRule.onNodeWithContentDescription(RIGHT_TO_LEFT)

    @Test
    fun rightToLeft_leftTapTurnsForward_rightTapTurnsBack() {
        show(3, CbzDirection.RightToLeft)

        reader.tapLeft()
        reader.assertBadge("2/3")
        reader.tapRight()
        reader.assertBadge("1/3")
        reader.tapRight()
        reader.assertBadge("1/3")
    }

    @Test
    fun rightToLeft_swipeRightTurnsForward_swipeLeftTurnsBack() {
        show(3, CbzDirection.RightToLeft)

        reader.swipeRight()
        reader.assertBadge("2/3")
        reader.swipeLeft()
        reader.assertBadge("1/3")
        reader.swipeLeft()
        reader.assertBadge("1/3")
    }

    @Test
    fun rightToLeft_zoomedSwipe_pansToTheEdgeFirst_thenTurnsForward() {
        show(3, CbzDirection.RightToLeft)
        reader.doubleTapCenter()

        reader.swipeRight()
        reader.assertBadge("1/3")
        reader.swipeRight()
        reader.assertBadge("2/3")
    }

    private fun thumbLeft(i: Int) = composeTestRule.onNodeWithTag("cbz_thumb_$i").getUnclippedBoundsInRoot().left

    @Test
    fun rightToLeft_thumbnailStrip_startsAtTheRightEdge_andRunsLeftward() {
        show(5, CbzDirection.RightToLeft)
        reader.tapStrip()

        val strip = composeTestRule.onNodeWithTag(CbzReaderRobot.PREVIEW).getUnclippedBoundsInRoot()
        assertEquals(strip.right, composeTestRule.onNodeWithTag("cbz_thumb_0").getUnclippedBoundsInRoot().right)
        assertTrue("thumb 1 left of thumb 0", thumbLeft(1) < thumbLeft(0))
        assertTrue("thumb 2 left of thumb 1", thumbLeft(2) < thumbLeft(1))
    }

    @Test
    fun leftToRight_thumbnailStrip_startsAtTheLeftEdge_andRunsRightward() {
        show(5, CbzDirection.LeftToRight)
        reader.tapStrip()

        val strip = composeTestRule.onNodeWithTag(CbzReaderRobot.PREVIEW).getUnclippedBoundsInRoot()
        assertEquals(strip.left, thumbLeft(0))
        assertTrue("thumb 1 right of thumb 0", thumbLeft(1) > thumbLeft(0))
    }

    @Test
    fun barToggle_switchesTheReadingDirection_andReportsIt() {
        show(3, CbzDirection.LeftToRight)
        reader.tapCenter()
        toggle().assertIsOff()

        toggle().performClick()
        composeTestRule.waitForIdle()
        toggle().assertIsOn()
        reader.assertTopBar(true)
        reader.assertBadge("1/3")
        reader.tapLeft()
        reader.assertBadge("2/3")

        toggle().performClick()
        composeTestRule.waitForIdle()
        toggle().assertIsOff()
        assertEquals(listOf(CbzDirection.RightToLeft, CbzDirection.LeftToRight), changes)
    }

    @Test
    fun store_keepsTheDirectionAcrossInstances() {
        assertEquals(CbzDirection.LeftToRight, CbzReadingStore(context).direction)

        CbzReadingStore(context).direction = CbzDirection.RightToLeft

        assertEquals(CbzDirection.RightToLeft, CbzReadingStore(context).direction)
    }

    @Test
    fun directionChosenInOneBook_appliesWhenAnotherBookOpens() {
        val first = writeCbz(File(tempFolder.root, "first.cbz"), 3)
        val second = writeCbz(File(tempFolder.root, "second.cbz"), 3)
        val reopen = reader.showReopenableViewer { session -> FileOperationSource.Local(if (session == 0) first else second) }
        reader.awaitBadge("1/3")
        toggle().performClick()
        composeTestRule.waitForIdle()

        reopen()
        reader.awaitBadge("1/3")
        reader.tapLeft()
        reader.assertBadge("2/3")
    }

    private companion object {
        const val RIGHT_TO_LEFT = "오른쪽에서 왼쪽으로 읽기"
    }
}
