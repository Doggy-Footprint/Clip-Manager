package com.doggy.clip_manager.feature.browser

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.isDisplayed
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class BrowserScreenRouteDeleteTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun deleteSelected_removesTheRowsWithoutAManualReloadAndEndsTheSelection() {
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)

        val dir = tempFolder.newFolder("route-root")
        val fileA = File(dir, "a.mp4").apply { writeBytes(ByteArray(1)) }
        val fileB = File(dir, "b.mp4").apply { writeBytes(ByteArray(1)) }

        val archives = ArchiveRepository()
        val browserViewModel = BrowserViewModel(TestDirFileRepository(dir), archives, InMemoryListingOptionsStore(), TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles)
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

        composeTestRule.onNodeWithText("선택").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("a.mp4").performClick()
        composeTestRule.onNodeWithText("b.mp4").performClick()
        composeTestRule.waitForIdle()
        assertEquals(2, operations.selected.value.size)

        composeTestRule.onNodeWithText("삭제").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.waitRunningMain(5_000) { !operations.busy.value && !fileA.exists() && !fileB.exists() }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("a.mp4").assertDoesNotExist()
        composeTestRule.onNodeWithText("b.mp4").assertDoesNotExist()
        assertTrue("selection must be cleared after delete completes", !operations.selectionMode.value)
        assertEquals(0, operations.selected.value.size)
        composeTestRule.onNodeWithText("선택").assertIsEnabled()
    }

    @Test
    fun delete_undoFromSnackbar_restoresTheFile() {
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val dir = tempFolder.newFolder("undo-root")
        val file = File(dir, "keep.mp4").apply { writeText("clip") }
        val archives = ArchiveRepository()
        val browserViewModel = BrowserViewModel(TestDirFileRepository(dir), archives, InMemoryListingOptionsStore(), TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles)
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            BrowserScreenRoute(navigator = RecordingNavigator(), viewModel = browserViewModel, operations = operations)
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithContentDescription("keep.mp4 메뉴").performClick()
        composeTestRule.onNodeWithText("삭제").performClick()
        composeTestRule.waitRunningMain(5_000) { !file.exists() }
        composeTestRule.waitRunningMain(5_000) {
            composeTestRule.onAllNodesWithText("1개 항목을 휴지통으로 옮겼습니다").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithText("실행 취소").performClick()

        composeTestRule.waitRunningMain(5_000) { file.exists() && !operations.busy.value }
        assertEquals("clip", file.readText())
        composeTestRule.waitRunningMain(5_000) {
            composeTestRule.onAllNodesWithText("keep.mp4").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun undo_scrollsTheRestoredRowIntoView() {
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val dir = tempFolder.newFolder("undo-scroll")
        val names = (0 until 40).map { "f%02d.txt".format(it) }
        names.forEach { File(dir, it).writeText(it) }
        val restored = File(dir, names[20])
        val archives = ArchiveRepository()
        val browserViewModel = BrowserViewModel(TestDirFileRepository(dir), archives, InMemoryListingOptionsStore(), TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles)
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            BrowserScreenRoute(navigator = RecordingNavigator(), viewModel = browserViewModel, operations = operations)
        }
        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodesWithText(names[0]).fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(20)

        composeTestRule.onNodeWithContentDescription("${restored.name} 메뉴").performClick()
        composeTestRule.onNodeWithText("삭제").performClick()
        composeTestRule.waitRunningMain(5_000) { !restored.exists() }
        composeTestRule.waitRunningMain(5_000) {
            composeTestRule.onAllNodesWithText("1개 항목을 휴지통으로 옮겼습니다").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("실행 취소").performClick()
        composeTestRule.waitRunningMain(5_000) { restored.exists() && !operations.busy.value }

        composeTestRule.waitRunningMain(5_000) {
            composeTestRule.onAllNodesWithText(restored.name).fetchSemanticsNodes().isNotEmpty() &&
                composeTestRule.onNodeWithText(restored.name).isDisplayed()
        }
    }

    @Test
    fun undo_scrollsARestoredRowOfCellsIntoView() {
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val dir = tempFolder.newFolder("undo-grid")
        val names = (0 until 40).map { "f%02d.txt".format(it) }
        names.forEach { File(dir, it).writeText(it) }
        val restored = listOf(File(dir, names[20]), File(dir, names[21]))
        val archives = ArchiveRepository()
        val browserViewModel = BrowserViewModel(TestDirFileRepository(dir), archives, InMemoryListingOptionsStore(layout = EntryLayout.GRID), TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles)
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            BrowserScreenRoute(navigator = RecordingNavigator(), viewModel = browserViewModel, operations = operations)
        }
        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodesWithText(names[0]).fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(20)

        composeTestRule.onNodeWithText(restored[0].name).performTouchInput { longClick() }
        composeTestRule.onNodeWithText(restored[1].name).performClick()
        composeTestRule.onNodeWithText("삭제").performClick()
        composeTestRule.waitRunningMain(5_000) { restored.none { it.exists() } }
        composeTestRule.waitRunningMain(5_000) {
            composeTestRule.onAllNodesWithText("2개 항목을 휴지통으로 옮겼습니다").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("실행 취소").performClick()
        composeTestRule.waitRunningMain(5_000) { restored.all { it.exists() } && !operations.busy.value }

        composeTestRule.waitRunningMain(5_000) {
            composeTestRule.onAllNodesWithText(restored[0].name).fetchSemanticsNodes().isNotEmpty() &&
                composeTestRule.onNodeWithText(restored[0].name).isDisplayed()
        }
    }
}
