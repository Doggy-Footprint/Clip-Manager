package com.doggy.clip_manager.feature.audioplayer

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-160dpi")
class SubtitleLineListTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val controls = RecordingControls()
    private var shown by mutableStateOf(
        pausedPane.copy(lines = List(60) { SubtitleLine(it * 2_000L, "대사 $it") }, lineIndex = 20, positionMs = 40_000),
    )

    @Before
    fun show() {
        rule.setContent {
            ClipTheme(dynamicColor = false) {
                Surface { AudioPlayerPane(shown, controls, loadPicture = ::localPicture, modifier = Modifier.fillMaxSize()) }
            }
        }
        rule.waitForIdle()
    }

    private fun line(index: Int) = rule.onNodeWithText("대사 $index")

    private fun SemanticsNodeInteraction.middle() = getUnclippedBoundsInRoot().let { (it.top + it.bottom) / 2 }

    private fun assertCentered(index: Int) {
        val gap = (line(index).middle() - rule.onNodeWithTag(SUBTITLE_LINES_TAG).middle()).value
        assertTrue("line $index is $gap dp off the middle", abs(gap) <= 1f)
    }

    private fun reachLine(index: Int) {
        shown = shown.copy(lineIndex = index)
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1_000)
    }

    private fun dragLines(by: Float) = rule.onNodeWithTag(SUBTITLE_LINES_TAG).performTouchInput {
        down(center)
        repeat(10) { moveBy(Offset(0f, by / 10)) }
        advanceEventTime(200)
        up()
    }

    @Test
    fun thePreviousCurrentAndNextLines_areShownWithTheCurrentInTheMiddle() {
        listOf(19, 20, 21).forEach { line(it).assertIsDisplayed().assertHeightIsAtLeast(48.dp) }
        line(20).assertIsSelected()
        line(19).assertIsNotSelected()
        assertCentered(20)
    }

    @Test
    fun theNextLine_movesToTheMiddleWhenItStarts() {
        shown = shown.copy(lineIndex = 21)
        rule.waitForIdle()

        line(21).assertIsSelected()
        assertCentered(21)
        shown = shown.copy(lineIndex = 50)
        rule.waitForIdle()
        assertCentered(50)
    }

    @Test
    fun beforeTheFirstLine_theFirstWaitsWithoutBeingCurrent() {
        shown = shown.copy(lineIndex = -1)
        rule.waitForIdle()

        line(0).assertIsNotSelected()
        assertCentered(0)
    }

    @Test
    fun afterADrag_theListReturnsToTheCurrentLineWithoutMovingPlayback() {
        rule.mainClock.autoAdvance = false
        dragLines(by = -300f)
        rule.mainClock.advanceTimeBy(1_000)
        line(20).assertIsNotDisplayed()

        rule.mainClock.advanceTimeBy(RETURN_TO_CURRENT_MS + 1_000)

        assertCentered(20)
        assertEquals(emptyList<Long>(), controls.seeks)
    }

    @Test
    fun aLineThatStartsWhileBrowsing_waitsUntilThePauseIsOver() {
        rule.mainClock.autoAdvance = false
        dragLines(by = -300f)
        rule.mainClock.advanceTimeBy(1_000)

        reachLine(21)
        line(21).assertIsNotDisplayed()
        rule.mainClock.advanceTimeBy(RETURN_TO_CURRENT_MS)
        rule.mainClock.advanceTimeBy(1_000)

        assertCentered(21)
        assertEquals(emptyList<Long>(), controls.seeks)
    }

    @Test
    fun aFingerHeldOnTheLines_keepsThemInPlace() {
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag(SUBTITLE_LINES_TAG).performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, -30f)) }
        }
        rule.mainClock.advanceTimeBy(RETURN_TO_CURRENT_MS * 3)
        reachLine(21)

        line(21).assertIsNotDisplayed()
        rule.onNodeWithTag(SUBTITLE_LINES_TAG).performTouchInput { up() }
    }

    @Test
    fun doubleTappingALine_seeksToItsStart() {
        line(21).performTouchInput { doubleClick() }
        rule.waitForIdle()

        assertEquals(listOf(42_000L), controls.seeks)
    }

    @Test
    fun aSingleTap_doesNotSeek() {
        line(21).performTouchInput { click() }
        rule.mainClock.advanceTimeBy(1_000)

        assertEquals(emptyList<Long>(), controls.seeks)
    }

    @Test
    fun aScreenReader_canMoveToALine() {
        line(21).performSemanticsAction(SemanticsActions.OnClick)

        assertEquals(listOf(42_000L), controls.seeks)
    }

    @Test
    @Config(qualifiers = "w360dp-h290dp-160dpi")
    fun inHalfAPhone_threeLinesFitAboveTheControls() {
        listOf(19, 20, 21).forEach { line(it).assertIsDisplayed() }
        assertCentered(20)
        rule.onNodeWithTag(SEEK_SLIDER_TAG).assertIsDisplayed()
    }
}
