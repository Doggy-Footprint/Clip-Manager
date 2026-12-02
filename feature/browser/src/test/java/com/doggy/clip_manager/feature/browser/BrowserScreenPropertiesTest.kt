package com.doggy.clip_manager.feature.browser

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.FileListing
import com.doggy.clip_manager.core.data.ListingOptions
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.operation.PropertiesDialog
import com.doggy.clip_manager.core.operation.PropertiesState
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
class BrowserScreenPropertiesTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun shows(text: String): Boolean =
        composeTestRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun showBrowser(dir: File): OperationViewModel {
        val archives = ArchiveRepository()
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        val entries = FileListing.arrange(FileListing.list(dir), ListingOptions())
        composeTestRule.setContent {
            BrowserScreen(
                uiState = BrowserUiState.Success(currentDir = dir, root = dir, entries = entries),
                permissionGranted = true,
                onRequestPermission = {},
                onEntryClick = {},
                onNavigateUp = {},
                operations = operations,
            )
        }
        return operations
    }

    @Test
    fun itemInfo_onAFolder_showsItsRecursiveSizeAndCounts() {
        val dir = tempFolder.newFolder("props-root")
        val album = File(dir, "album").apply { mkdir() }
        File(album, "a.jpg").writeBytes(ByteArray(100))
        File(album, "raw").mkdir()
        File(album, "raw/b.dng").writeBytes(ByteArray(23))
        showBrowser(dir)

        composeTestRule.onNodeWithContentDescription("album 메뉴").performClick()
        composeTestRule.onNodeWithText("정보").performClick()

        composeTestRule.waitUntil(5_000) { shows("파일 2개, 폴더 1개") }
        composeTestRule.onNodeWithText("폴더").assertExists()
        composeTestRule.onNodeWithText(album.absolutePath).assertExists()
        composeTestRule.onNodeWithText("(123 바이트)", substring = true).assertExists()
    }

    @Test
    fun itemInfo_onAFile_showsTypeSizeAndDate() {
        val dir = tempFolder.newFolder("props-file")
        File(dir, "clip.mp4").writeBytes(ByteArray(2048))
        showBrowser(dir)

        composeTestRule.onNodeWithContentDescription("clip.mp4 메뉴").performClick()
        composeTestRule.onNodeWithText("정보").performClick()

        composeTestRule.waitUntil(5_000) { shows("동영상 (MP4)") }
        composeTestRule.onNodeWithText("(2,048 바이트)", substring = true).assertExists()
        composeTestRule.onNodeWithText("수정한 날짜").assertExists()
    }

    @Test
    fun selectionInfo_showsCountAndTotalSize() {
        val dir = tempFolder.newFolder("props-selection")
        File(dir, "a.mp4").writeBytes(ByteArray(10))
        File(dir, "b.mp4").writeBytes(ByteArray(5))
        showBrowser(dir)

        composeTestRule.onNodeWithText("선택").performClick()
        composeTestRule.onNodeWithText("a.mp4").performClick()
        composeTestRule.onNodeWithText("b.mp4").performClick()
        composeTestRule.onNodeWithContentDescription("더보기").performClick()
        composeTestRule.onNodeWithText("정보").performClick()

        composeTestRule.waitUntil(5_000) { shows("(15 바이트)") }
        composeTestRule.onNodeWithText("2개").assertExists()
        composeTestRule.onNodeWithText("파일 2개, 폴더 0개").assertExists()
    }

    @Test
    fun dialog_whileMeasuring_showsProgressInsteadOfSize() {
        val folder = tempFolder.newFolder("measuring")
        composeTestRule.setContent {
            PropertiesDialog(PropertiesState.Measuring(listOf(FileOperationSource.Local(folder))), onDismiss = {})
        }

        composeTestRule.onNodeWithTag("propertiesMeasuring").assertExists()
        composeTestRule.onNodeWithText("measuring").assertExists()
        composeTestRule.onNodeWithText("크기").assertDoesNotExist()
    }
}
