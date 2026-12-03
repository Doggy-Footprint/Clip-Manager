package com.doggy.clip_manager.feature.documentviewer.text

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TextViewerTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>(effectContext = StandardTestDispatcher())

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun open(name: String, bytes: ByteArray) {
        val file = File(tempFolder.root, name).also { it.writeBytes(bytes) }
        composeTestRule.setContent { TextViewer(file, detectEncoding(file)) }
    }

    @Test
    fun manyLines_openAtTheTopAndScrollToTheLastLine() {
        open("big.log", (0 until 20_000).joinToString("\n") { "line $it" }.toByteArray())
        composeTestRule.waitUntilAtLeastOneExists(hasText("line 0"), 5_000)
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(19_999)
        composeTestRule.waitUntilAtLeastOneExists(hasText("line 19999"), 5_000)
    }

    @Test
    fun scrollingBackUpAfterReadingToTheEnd_keepsEveryLineOnScreen() {
        val blocks = 60
        open("long.log", (0 until blocks * LINES_PER_BLOCK).joinToString("\n") { "line $it" }.toByteArray())
        composeTestRule.waitUntilAtLeastOneExists(hasText("line 0"), 5_000)
        val list = composeTestRule.onNode(hasScrollToIndexAction())
        for (block in 0 until blocks) {
            list.performScrollToIndex(block * LINES_PER_BLOCK)
            composeTestRule.waitUntilAtLeastOneExists(hasText("line ${block * LINES_PER_BLOCK}"), 5_000)
        }
        for (block in blocks - 1 downTo 1) {
            val firstLine = block * LINES_PER_BLOCK
            list.performScrollToIndex(firstLine - 8)
            composeTestRule.waitUntilAtLeastOneExists(hasText("line ${firstLine - 8}"), 5_000)
            composeTestRule.onNodeWithText("line $firstLine").assertIsDisplayed()
        }
    }

    @Test
    fun windowsLineEndings_showWithoutCarriageReturns() {
        open("windows.txt", "first\r\nsecond\r\n".toByteArray())
        composeTestRule.waitUntilAtLeastOneExists(hasText("first"), 5_000)
        composeTestRule.onNodeWithText("second").assertExists()
    }

    @Test
    fun utf16FileWithBom_showsText() {
        open("utf16.txt", byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "가나\nabc".toByteArray(Charsets.UTF_16LE))
        composeTestRule.waitUntilAtLeastOneExists(hasText("가나"), 5_000)
        composeTestRule.onNodeWithText("abc").assertExists()
    }

    private fun fontSizeOf(text: String): TextUnit {
        val layouts = mutableListOf<TextLayoutResult>()
        val getLayout = composeTestRule.onNodeWithText(text).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult]
        getLayout.action?.invoke(layouts)
        return layouts.single().layoutInput.style.fontSize
    }

    private fun assertLineOnScreenOnceLoaded(text: String) {
        composeTestRule.waitUntilAtLeastOneExists(hasText(text), 5_000)
        composeTestRule.onNodeWithText(text).assertIsDisplayed()
    }

    @Test
    fun find_countsMatchesAndStepsThroughThemWithWraparound() {
        open("notes.txt", (0 until 400).joinToString("\n") { if (it in setOf(10, 200, 350)) "needle at $it" else "line $it" }.toByteArray())
        composeTestRule.waitUntilAtLeastOneExists(hasText("line 0"), 5_000)
        composeTestRule.onNodeWithContentDescription("찾기").performClick()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("NEEDLE")
        composeTestRule.waitUntilAtLeastOneExists(hasText("1/3"), 5_000)
        assertLineOnScreenOnceLoaded("needle at 10")
        composeTestRule.onNodeWithContentDescription("다음 결과").performClick()
        composeTestRule.waitUntilAtLeastOneExists(hasText("2/3"), 5_000)
        assertLineOnScreenOnceLoaded("needle at 200")
        composeTestRule.onNodeWithContentDescription("다음 결과").performClick()
        composeTestRule.waitUntilAtLeastOneExists(hasText("3/3"), 5_000)
        assertLineOnScreenOnceLoaded("needle at 350")
        composeTestRule.onNodeWithContentDescription("다음 결과").performClick()
        composeTestRule.waitUntilAtLeastOneExists(hasText("1/3"), 5_000)
        assertLineOnScreenOnceLoaded("needle at 10")
        composeTestRule.onNodeWithContentDescription("이전 결과").performClick()
        composeTestRule.waitUntilAtLeastOneExists(hasText("3/3"), 5_000)
    }

    @Test
    fun find_withNoMatches_saysZero() {
        open("notes.txt", "alpha\nbeta".toByteArray())
        composeTestRule.waitUntilAtLeastOneExists(hasText("alpha"), 5_000)
        composeTestRule.onNodeWithContentDescription("찾기").performClick()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("gamma")
        composeTestRule.waitUntilAtLeastOneExists(hasText("0/0"), 5_000)
    }

    @Test
    fun largerText_isKeptWhenTheViewerOpensAgain() {
        val file = File(tempFolder.root, "notes.txt").also { it.writeText("hello\nworld") }
        var shown by mutableStateOf(true)
        composeTestRule.setContent { if (shown) TextViewer(file, detectEncoding(file)) }
        composeTestRule.waitUntilAtLeastOneExists(hasText("hello"), 5_000)
        assertEquals(DEFAULT_TEXT_SP.sp, fontSizeOf("hello"))
        composeTestRule.onNodeWithText("A+").performClick()
        composeTestRule.onNodeWithText("A+").performClick()
        composeTestRule.waitForIdle()
        assertEquals((DEFAULT_TEXT_SP + 2 * TEXT_SP_STEP).sp, fontSizeOf("hello"))
        shown = false
        composeTestRule.waitForIdle()
        shown = true
        composeTestRule.waitUntilAtLeastOneExists(hasText("hello"), 5_000)
        assertEquals((DEFAULT_TEXT_SP + 2 * TEXT_SP_STEP).sp, fontSizeOf("hello"))
        composeTestRule.onNodeWithText("A-").performClick()
        composeTestRule.waitForIdle()
        assertEquals((DEFAULT_TEXT_SP + TEXT_SP_STEP).sp, fontSizeOf("hello"))
    }
}
