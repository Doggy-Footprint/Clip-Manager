package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi")
class PlayerSpeedTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun speedChoice(label: String): SemanticsMatcher = hasText(label) and isSelectable()

    private fun openMenu(state: PlayerUiState, calls: Calls = Calls()) {
        rule.setPlayer(state, calls)
        rule.onNode(desc(Desc.MORE)).performClick()
        rule.waitForIdle()
    }

    @Test
    fun quickMenu_offersQuarterStepsFromQuarterToDoubleSpeedWithNormalSelected() {
        openMenu(harnessBaseState)

        rule.onNodeWithText("재생 속도").assertExists()
        val labels = listOf("0.25x", "0.5x", "0.75x", "1.0x", "1.25x", "1.5x", "1.75x", "2.0x")
        labels.forEach { rule.onNode(speedChoice(it)).assertExists() }
        rule.onNode(speedChoice("1.0x")).assertIsSelected()
        rule.onNode(speedChoice("2.0x")).assertIsNotSelected()
    }

    @Test
    fun quickMenu_marksTheCurrentSpeed() {
        openMenu(harnessBaseState.copy(speed = 1.5f))

        rule.onNode(speedChoice("1.5x")).assertIsSelected()
        rule.onNode(speedChoice("1.0x")).assertIsNotSelected()
    }

    @Test
    fun choosingSpeeds_reportsEachChosenSpeed() {
        val calls = Calls()
        openMenu(harnessBaseState, calls)

        rule.onNode(speedChoice("2.0x")).performClick()
        rule.onNode(speedChoice("0.5x")).performClick()

        assertEquals(listOf(2f, 0.5f), calls.speeds)
    }

    @Test
    fun topBar_showsAChangedSpeed() {
        rule.setPlayer(harnessBaseState.copy(speed = 1.75f), Calls())

        rule.onNodeWithText("1.75x").assertIsDisplayed()
    }

    @Test
    fun topBar_hidesTheNormalSpeed() {
        rule.setPlayer(harnessBaseState, Calls())

        rule.onNodeWithText("1.0x").assertDoesNotExist()
    }

    @Test
    fun speedNumber_keepsOneDecimalAndTheQuarterDigits() {
        assertEquals(
            listOf("0.25", "0.5", "0.75", "1.0", "1.25", "1.5", "1.75", "2.0"),
            PLAYBACK_SPEEDS.map(::speedNumber),
        )
    }
}
