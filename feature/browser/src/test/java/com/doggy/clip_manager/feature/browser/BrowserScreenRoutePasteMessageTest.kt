package com.doggy.clip_manager.feature.browser

import android.Manifest
import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.OperationDestination
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class BrowserScreenRoutePasteMessageTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun awaitUntil(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            check(System.currentTimeMillis() <= deadline) { "condition not met within ${timeoutMs}ms" }
            Thread.sleep(5)
        }
    }

    private fun setUpRoute(dir: File): Pair<BrowserViewModel, OperationViewModel> {
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE)
        val archives = ArchiveRepository()
        val browserViewModel = BrowserViewModel(TestDirFileRepository(dir), archives, InMemoryListingOptionsStore(), InMemoryBookmarkStore())
        val trash = TrashRepository(context, archives) { System.currentTimeMillis() }
        val operations = OperationViewModel(FileOperationRepository(context, archives), trash)

        composeTestRule.setContent {
            BrowserScreenRoute(
                navigator = RecordingNavigator(),
                viewModel = browserViewModel,
                operations = operations,
            )
        }
        composeTestRule.waitForIdle()
        return browserViewModel to operations
    }

    @Test
    fun paste_V14_missingContentUri_showsFailureSnackbar() {
        val dir = tempFolder.newFolder("paste-fail-root")
        val destination = tempFolder.newFolder("paste-fail-dest")
        val (_, operations) = setUpRoute(dir)

        val missingUri = Uri.parse("content://com.doggy.clip_manager.test.nonexistent/media/missing")
        composeTestRule.runOnUiThread {
            operations.enterSelection()
            operations.toggle(FileOperationSource.Content(missingUri.toString(), "missing.bin"))
            operations.stage(move = false)
        }
        composeTestRule.waitForIdle()

        composeTestRule.runOnUiThread { operations.paste(OperationDestination.Directory(destination)) }

        awaitUntil { operations.message.value != null }
        val capturedMessage = operations.message.value
        assertTrue("a non-empty failure message must be produced for a missing content URI", !capturedMessage.isNullOrBlank())
        composeTestRule.waitUntilAtLeastOneExists(hasText(capturedMessage!!, substring = true), 5_000)

        composeTestRule.onNode(hasText(capturedMessage, substring = true)).assertExists()
    }

    @Test
    fun paste_V14_skippedConflict_showsSkippedCountMessage() {
        val dir = tempFolder.newFolder("paste-skip-root")
        val destination = tempFolder.newFolder("paste-skip-dest")
        val conflictingSource = File(dir, "conflict.txt").apply { writeText("source-content") }
        File(destination, "conflict.txt").writeText("existing-content")
        val (_, operations) = setUpRoute(dir)

        composeTestRule.onNodeWithText("선택").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("conflict.txt").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("복사").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.runOnUiThread { operations.paste(OperationDestination.Directory(destination)) }
        awaitUntil { operations.conflict.value != null }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("건너뛰기").performClick()
        composeTestRule.waitForIdle()

        awaitUntil { operations.message.value != null }
        composeTestRule.waitUntilAtLeastOneExists(hasText("건너뜀", substring = true), 5_000)

        composeTestRule.onNode(hasText("건너뜀", substring = true)).assertExists()
        org.junit.Assert.assertEquals("existing-content", File(destination, "conflict.txt").readText())
    }
}
