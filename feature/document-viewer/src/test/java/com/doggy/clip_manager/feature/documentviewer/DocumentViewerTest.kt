package com.doggy.clip_manager.feature.documentviewer

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import org.junit.Assert.assertEquals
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
    val composeTestRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun o7_viewerScreen_textSource_backButtonInvokesOnClose() {
        val txt = File(tempFolder.root, "note.txt").also { it.writeText("hello") }
        var closed = 0
        val sources = SourceReader(context, ArchiveRepository())
        composeTestRule.setContent {
            DocumentViewerScreen(source = FileOperationSource.Local(txt), onClose = { closed++ }, sources = sources)
        }
        composeTestRule.waitUntilAtLeastOneExists(hasContentDescription("뒤로"), 5_000)
        composeTestRule.onNode(hasContentDescription("뒤로")).assertHasClickAction().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, closed)
    }
}
