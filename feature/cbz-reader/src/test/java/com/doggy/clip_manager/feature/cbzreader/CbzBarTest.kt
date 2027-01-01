package com.doggy.clip_manager.feature.cbzreader

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CbzBarTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val rule = createComposeRule()

    private val robot = CbzReaderRobot(rule)

    @Test
    fun theBar_isThereWhenABookOpens_andLeavesWithTheFirstTurnOfAPage() {
        robot.show(pageCount = 5, openingBar = true)
        robot.assertTopBar(shown = true)
        rule.onNodeWithText("book").assertExists()

        robot.tapRight()

        robot.assertBadge("2/5")
        robot.assertTopBar(shown = false)
    }

    @Test
    fun aBarThatWasAskedFor_staysWhilePagesAreTurned() {
        robot.show(pageCount = 5)
        robot.tapCenter()

        robot.tapRight()

        robot.assertBadge("2/5")
        robot.assertTopBar(shown = true)
    }

    @Test
    fun theBar_opensThePageList() {
        robot.show(pageCount = 5, openingBar = true)

        rule.onNodeWithContentDescription("페이지 목록").performClick()

        robot.assertPreview(shown = true)
    }

    @Test
    fun theBar_entersAndLeavesFullScreen() {
        var fullscreen by mutableStateOf(false)
        val asked = mutableListOf<Boolean>()
        robot.show(pageCount = 5, openingBar = true) { count, load ->
            CbzReader(
                title = "book",
                pageCount = count,
                loadPage = load,
                onClose = {},
                fullscreen = fullscreen,
                onFullscreenChange = {
                    asked += it
                    fullscreen = it
                },
            )
        }

        rule.onNodeWithContentDescription("전체화면").performClick()
        rule.onNodeWithContentDescription("전체화면 종료").performClick()

        assertEquals(listOf(true, false), asked)
    }

    @Test
    fun withoutAShellThatCanFillTheScreen_theBarDoesNotOfferIt() {
        robot.show(pageCount = 5, openingBar = true)

        rule.onNodeWithContentDescription("전체화면").assertDoesNotExist()
    }
}
