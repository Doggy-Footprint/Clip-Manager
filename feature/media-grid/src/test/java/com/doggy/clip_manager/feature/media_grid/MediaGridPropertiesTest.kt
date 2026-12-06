package com.doggy.clip_manager.feature.media_grid

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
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
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaGridPropertiesTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun shows(text: String): Boolean =
        composeTestRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun entryFor(file: File, id: Int) = MediaEntry(
        uri = "content://media/external/video/media/$id",
        filePath = file.absolutePath,
        displayName = file.name,
        kind = MediaKind.VIDEO,
        bucketName = null,
        dateModifiedSeconds = 0,
        durationMs = null,
    )

    private fun showGrid(entries: List<MediaEntry>) {
        val archives = ArchiveRepository()
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            MediaGridScreen(
                uiState = MediaGridUiState.Success(entries),
                permissionGranted = true,
                onRequestPermission = {},
                onEntryClick = {},
                operations = operations,
            )
        }
    }

    @Test
    fun itemInfo_showsTheFilesPathTypeAndSize() {
        val file = tempFolder.newFile("holiday.mp4").apply { writeBytes(ByteArray(55)) }
        showGrid(listOf(entryFor(file, 1)))

        composeTestRule.onNodeWithText("holiday.mp4").performTouchInput { longClick() }
        composeTestRule.onNodeWithContentDescription("더보기").performClick()
        composeTestRule.onNodeWithText("정보").performClick()

        composeTestRule.waitRunningMain(5_000) { shows("(55 바이트)") }
        composeTestRule.onNodeWithText(file.absolutePath).assertExists()
        composeTestRule.onNodeWithText("동영상 (MP4)").assertExists()
    }

    @Test
    fun selectionInfo_showsCountAndTotalSize() {
        val first = tempFolder.newFile("a.mp4").apply { writeBytes(ByteArray(30)) }
        val second = tempFolder.newFile("b.mp4").apply { writeBytes(ByteArray(12)) }
        showGrid(listOf(entryFor(first, 1), entryFor(second, 2)))

        composeTestRule.onNodeWithText("선택").performClick()
        composeTestRule.onNodeWithText("a.mp4").performClick()
        composeTestRule.onNodeWithText("b.mp4").performClick()
        composeTestRule.onNodeWithContentDescription("더보기").performClick()
        composeTestRule.onNodeWithText("정보").performClick()

        composeTestRule.waitRunningMain(5_000) { shows("(42 바이트)") }
        composeTestRule.onNodeWithText("2개").assertExists()
    }
}
