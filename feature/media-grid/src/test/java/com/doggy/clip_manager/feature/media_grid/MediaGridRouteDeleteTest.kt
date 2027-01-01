package com.doggy.clip_manager.feature.media_grid

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import java.io.File
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
@OptIn(ExperimentalTestApi::class)
class MediaGridRouteDeleteTest {

    @get:Rule
    val composeTestRule = createComposeRule(effectContext = StandardTestDispatcher())

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        TestPlainMediaContentProvider.reset()
    }

    @Test
    fun deleteSelected_removesTheCellsWithoutAManualReloadAndEndsTheSelection() {
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        Robolectric.buildContentProvider(TestPlainMediaContentProvider::class.java)
            .create(TestPlainMediaContentProvider.AUTHORITY)
        val uriA = TestPlainMediaContentProvider.register("route-del-a", "a".toByteArray())
        val uriB = TestPlainMediaContentProvider.register("route-del-b", "b".toByteArray())
        val entryA = MediaEntry(
            uri = uriA.toString(), filePath = null, displayName = "route-del-a-video",
            kind = MediaKind.VIDEO, bucketName = null, dateModifiedSeconds = 0, durationMs = null,
        )
        val entryB = MediaEntry(
            uri = uriB.toString(), filePath = null, displayName = "route-del-b-video",
            kind = MediaKind.VIDEO, bucketName = null, dateModifiedSeconds = 0, durationMs = null,
        )
        val mediaGridViewModel = GridBackend { kind ->
            listOf(entryA, entryB).filter { it.kind == kind && TestPlainMediaContentProvider.stillPresent(it.uri.substringAfterLast('/')) }
        }.viewModel()
        val archives = ArchiveRepository()
        val trash = TrashRepository(context, archives) { System.currentTimeMillis() }
        val operations = OperationViewModel(FileOperationRepository(context, archives), trash)

        composeTestRule.setContent {
            MediaGridRoute(
                kind = MediaKind.VIDEO,
                navigator = RecordingNavigator(),
                viewModel = mediaGridViewModel,
                operations = operations,
            )
        }
        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodesWithText(entryA.displayName).fetchSemanticsNodes().isNotEmpty() }

        composeTestRule.onNodeWithText("선택").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(entryA.displayName).performClick()
        composeTestRule.onNodeWithText(entryB.displayName).performClick()
        composeTestRule.waitForIdle()
        assertEquals(2, operations.selected.value.size)

        composeTestRule.onNodeWithText("삭제").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.waitRunningMain(5_000) {
            !operations.busy.value &&
                !TestPlainMediaContentProvider.stillPresent("route-del-a") &&
                !TestPlainMediaContentProvider.stillPresent("route-del-b") &&
                listOf(entryA, entryB).all { composeTestRule.onAllNodesWithText(it.displayName).fetchSemanticsNodes().isEmpty() }
        }

        composeTestRule.onNodeWithText(entryA.displayName).assertDoesNotExist()
        composeTestRule.onNodeWithText(entryB.displayName).assertDoesNotExist()
        assertTrue("selection must be cleared after delete completes", !operations.selectionMode.value)
        assertEquals(0, operations.selected.value.size)
        composeTestRule.onNodeWithText("선택").assertIsEnabled()
    }

    @Test
    fun deletedFile_canBeBroughtBackFromTheMessage() {
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val file = File(context.getExternalFilesDir(null), "kept.mp4").apply { writeText("video") }
        val entry = mediaEntry("kept.mp4", path = file.path)
        val archives = ArchiveRepository()
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        val viewModel = GridBackend { kind -> listOf(entry).filter { it.kind == kind && file.exists() } }.viewModel()
        composeTestRule.setContent {
            MediaGridRoute(kind = MediaKind.VIDEO, navigator = RecordingNavigator(), viewModel = viewModel, operations = operations)
        }
        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodesWithText("kept.mp4").fetchSemanticsNodes().isNotEmpty() }

        composeTestRule.onNodeWithText("선택").performClick()
        composeTestRule.onNodeWithText("kept.mp4").performClick()
        composeTestRule.onNodeWithText("삭제").performClick()

        composeTestRule.waitRunningMain(5_000) { !operations.busy.value && !file.exists() }
        assertEquals(listOf("kept.mp4"), operations.shellUndoableTrash.value.map { it.name })
    }
}
