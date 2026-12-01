package com.doggy.clip_manager.feature.documentviewer.text

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TextViewerTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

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
}
