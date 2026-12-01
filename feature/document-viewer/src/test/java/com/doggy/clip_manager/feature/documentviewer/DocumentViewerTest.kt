package com.doggy.clip_manager.feature.documentviewer

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DocumentViewerTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private var closed = 0

    private fun openText(text: String) {
        val txt = File(tempFolder.root, "note.txt").also { it.writeText(text) }
        val sources = SourceReader(context, ArchiveRepository())
        composeTestRule.setContent {
            DocumentViewerScreen(source = FileOperationSource.Local(txt), onClose = { closed++ }, sources = sources)
        }
        composeTestRule.waitUntilAtLeastOneExists(hasText(text), 5_000)
    }

    @Test
    fun o7_viewerScreen_textSource_backButtonInvokesOnClose() {
        openText("hello")
        composeTestRule.onNode(hasContentDescription("뒤로")).assertHasClickAction().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, closed)
    }

    @Test
    fun textSource_systemBackInvokesOnClose() {
        openText("hello")
        composeTestRule.runOnUiThread { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()
        assertEquals(1, closed)
    }

    @Test
    fun textSource_firstLineStartsBelowTheCloseControl() {
        openText("first line")
        val close = composeTestRule.onNode(hasContentDescription("뒤로")).getUnclippedBoundsInRoot()
        val text = composeTestRule.onNodeWithText("first line").getUnclippedBoundsInRoot()
        assertTrue("text $text starts under close $close", text.top >= close.bottom)
    }

    @Test
    fun textSource_closeBarShowsTheFileName() {
        openText("hello")
        composeTestRule.onNodeWithText("note.txt").assertExists()
    }
}
