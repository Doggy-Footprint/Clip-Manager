package com.doggy.clip_manager.feature.cbzreader

import androidx.activity.ComponentActivity
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CbzTakenTouchTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val reader = CbzReaderRobot(composeTestRule)

    @Test
    fun aTouchOnTheRightEdgeThatTheSystemTakesForBack_turnsNoPage() {
        reader.show(3)

        reader.pressThenSystemTakesTheTouchAt(reader.dp(296f), reader.dp(80f))

        reader.assertBadge("1/3")
    }

    @Test
    fun aTouchOnTheLeftEdgeThatTheSystemTakesForBack_turnsNoPage() {
        reader.show(3)
        reader.tapRight()

        reader.pressThenSystemTakesTheTouchAt(reader.dp(4f), reader.dp(80f))

        reader.assertBadge("2/3")
    }

    @Test
    fun anOrdinaryTapAfterATakenTouch_stillTurnsThePage() {
        reader.show(3)
        reader.pressThenSystemTakesTheTouchAt(reader.dp(296f), reader.dp(80f))

        reader.tapRight()

        reader.assertBadge("2/3")
    }
}
