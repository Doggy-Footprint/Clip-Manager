package com.doggy.clip_manager.feature.browser

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.operation.OperationViewModel
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BrowserScreenCompactTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun theUpButtonInTheStrip_hasANameForTalkBack() {
        val root = File("/storage/emulated/0")
        var wentUp = false
        composeTestRule.setContent {
            BrowserScreen(
                uiState = BrowserUiState.Success(currentDir = File(root, "Movies"), root = root, entries = emptyList()),
                permissionGranted = true,
                onRequestPermission = {},
                onEntryClick = {},
                onNavigateUp = { wentUp = true },
                compact = true,
            )
        }

        composeTestRule.onNodeWithContentDescription("상위 폴더로").performClick()

        assertEquals(true, wentUp)
    }

    @Test
    fun longClickCompactCell_keepsOpeningTheItemMenuInsteadOfSelecting() {
        val archives = ArchiveRepository()
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        val dir = File("/storage/emulated/0")
        composeTestRule.setContent {
            BrowserScreen(
                uiState = BrowserUiState.Success(
                    currentDir = dir,
                    root = dir,
                    entries = listOf(FileEntry(File(dir, "notes.txt"), isDirectory = false, isVideo = false)),
                ),
                permissionGranted = true,
                onRequestPermission = {},
                onEntryClick = {},
                onNavigateUp = {},
                compact = true,
                operations = operations,
            )
        }

        composeTestRule.onNodeWithText("notes.txt").performTouchInput { longClick() }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("정보").assertIsDisplayed()
        assertEquals(false, operations.selectionMode.value)
    }
}
