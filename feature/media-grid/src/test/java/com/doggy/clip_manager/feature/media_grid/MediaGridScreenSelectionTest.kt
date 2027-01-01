package com.doggy.clip_manager.feature.media_grid

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.operation.SELECTION_MARK_TAG
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaGridScreenSelectionTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun newOperationsViewModel(): OperationViewModel {
        val archives = ArchiveRepository()
        val trash = TrashRepository(context, archives) { System.currentTimeMillis() }
        return OperationViewModel(FileOperationRepository(context, archives), trash)
    }

    private fun entriesFor(kind: MediaKind) = listOf(
        MediaEntry(
            uri = "content://media/$kind/1",
            filePath = null,
            displayName = "entry-a-$kind",
            kind = kind,
            bucketName = null,
            dateModifiedSeconds = 0,
            durationMs = null,
        ),
        MediaEntry(
            uri = "content://media/$kind/2",
            filePath = null,
            displayName = "entry-b-$kind",
            kind = kind,
            bucketName = null,
            dateModifiedSeconds = 0,
            durationMs = null,
        ),
    )

    private fun ComposeContentTestRule.setMediaGrid(operations: OperationViewModel, entries: List<MediaEntry>) {
        setContent {
            MediaGridScreen(
                uiState = loaded(entries),
                permissionGranted = true,
                onRequestPermission = {},
                onOpen = {},
                operations = operations,
            )
        }
    }

    @Test
    fun selecting_marksEveryFile_andCanTakeThemAll() {
        val operations = newOperationsViewModel()
        val entries = entriesFor(MediaKind.VIDEO)
        composeTestRule.setMediaGrid(operations, entries)
        composeTestRule.onAllNodesWithTag(SELECTION_MARK_TAG, useUnmergedTree = true).assertCountEquals(0)

        composeTestRule.onNodeWithText("선택").performClick()
        composeTestRule.onAllNodesWithTag(SELECTION_MARK_TAG, useUnmergedTree = true).assertCountEquals(2)
        composeTestRule.onNodeWithText("전체 선택").performClick()

        composeTestRule.onNodeWithText("선택 해제 (2)").assertIsEnabled()
        assertEquals(entries.map { it.toSource() }, operations.selected.value)
    }

    private fun runSixItemScenario(kind: MediaKind) {
        val operations = newOperationsViewModel()
        val entries = entriesFor(kind)
        composeTestRule.setMediaGrid(operations, entries)

        composeTestRule.onNodeWithText("선택").performClick()
        composeTestRule.waitForIdle()
        assertTrue(operations.selectionMode.value)
        composeTestRule.onNodeWithText("선택 해제 (0)").assertIsEnabled()

        composeTestRule.onNodeWithText("복사").assertIsNotEnabled()
        composeTestRule.onNodeWithText("이동").assertIsNotEnabled()
        composeTestRule.onNodeWithContentDescription("더보기").assertIsNotEnabled()
        composeTestRule.onNodeWithText("삭제").assertIsNotEnabled()

        composeTestRule.onNodeWithText(entries[0].displayName).performClick()
        composeTestRule.onNodeWithText(entries[1].displayName).performClick()
        composeTestRule.waitForIdle()
        assertEquals(2, operations.selected.value.size)
        composeTestRule.onNodeWithText("선택 해제 (2)").assertIsEnabled()

        composeTestRule.onNodeWithText("선택 해제 (2)").performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, operations.selected.value.size)
        assertTrue(!operations.selectionMode.value)

        composeTestRule.onNodeWithText("선택").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(entries[0].displayName).performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, operations.selected.value.size)
        composeTestRule.runOnUiThread { operations.leaveScreen() }
        composeTestRule.waitForIdle()
        assertTrue(!operations.selectionMode.value)
        assertEquals(0, operations.selected.value.size)

        composeTestRule.onNodeWithText(entries[1].displayName).performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        assertTrue(operations.selectionMode.value)
        assertEquals(listOf(entries[1].toSource()), operations.selected.value)
        composeTestRule.onNodeWithText("선택 해제 (1)").assertIsDisplayed()
        composeTestRule.onNodeWithText("복사").assertIsEnabled()
    }

    @Test
    fun videoCells_selectTapClearLeaveAndLongPress_driveTheSelection() = runSixItemScenario(MediaKind.VIDEO)

    @Test
    fun audioCells_selectTapClearLeaveAndLongPress_driveTheSelection() = runSixItemScenario(MediaKind.AUDIO)

    @Test
    fun imageCells_selectTapClearLeaveAndLongPress_driveTheSelection() = runSixItemScenario(MediaKind.IMAGE)
}
