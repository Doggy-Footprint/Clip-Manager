package com.doggy.clip_manager.feature.browser

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BrowserScreenPlayingRowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun playingRow_isMarkedPlayingWhileOnlyTheChosenRowReadsAsSelected() {
        val archives = ArchiveRepository()
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        val dir = tempFolder.newFolder("playing-root")
        val playing = File(dir, "playing.mp4").apply { writeBytes(ByteArray(1)) }
        val chosen = File(dir, "chosen.mp4").apply { writeBytes(ByteArray(1)) }
        val state = BrowserUiState.Success(
            currentDir = dir,
            root = dir,
            entries = listOf(
                FileEntry(playing, isDirectory = false, isVideo = true),
                FileEntry(chosen, isDirectory = false, isVideo = true),
            ),
        )
        composeTestRule.setContent {
            BrowserScreen(
                uiState = state,
                permissionGranted = true,
                onRequestPermission = {},
                onEntryClick = {},
                onNavigateUp = {},
                playingPath = playing.absolutePath,
                operations = operations,
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.runOnUiThread { operations.beginSelection(FileOperationSource.Local(chosen)) }
        composeTestRule.waitForIdle()

        composeTestRule.onNode(hasText(chosen.name) and isSelected()).assertExists()
        composeTestRule.onAllNodes(hasText(playing.name) and isSelected()).assertCountEquals(0)
        composeTestRule.onNode(hasText(playing.name) and hasContentDescription("재생 중")).assertExists()
        composeTestRule.onAllNodes(hasText(chosen.name) and hasContentDescription("재생 중")).assertCountEquals(0)
    }
}
