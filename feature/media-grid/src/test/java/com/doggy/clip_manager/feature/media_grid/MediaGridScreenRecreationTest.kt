package com.doggy.clip_manager.feature.media_grid

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaGridScreenRecreationTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val operations: OperationViewModel = run {
        val archives = ArchiveRepository()
        OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
    }

    private val entries = listOf("beach.mp4", "city.mp4").mapIndexed { index, name ->
        MediaEntry(
            uri = "content://media/external/video/media/$index",
            filePath = null,
            displayName = name,
            kind = MediaKind.VIDEO,
            bucketName = null,
            dateModifiedSeconds = 0,
            durationMs = null,
        )
    }

    @Composable
    private fun Grid() = MediaGridScreen(
        uiState = MediaGridUiState.Success(entries),
        permissionGranted = true,
        onRequestPermission = {},
        onEntryClick = {},
        operations = operations,
        zipDir = folder.root,
    )

    private fun selectBoth() {
        composeTestRule.onNodeWithText(entries[0].displayName).performTouchInput { longClick() }
        composeTestRule.onNodeWithText(entries[1].displayName).performClick()
        composeTestRule.waitForIdle()
        assertEquals(2, operations.selected.value.size)
    }

    @Test
    fun recreatingTheActivity_keepsTheSelectionAndTheZipNameBeingTyped() {
        val restoration = StateRestorationTester(composeTestRule)
        restoration.setContent { Grid() }
        selectBoth()
        composeTestRule.onNodeWithContentDescription("더보기").performClick()
        composeTestRule.onNodeWithText("ZIP").performClick()
        composeTestRule.onNodeWithTag(ZIP_NAME_FIELD_TAG).performTextReplacement("holiday")

        restoration.emulateSavedInstanceStateRestore()

        assertTrue(operations.selectionMode.value)
        assertEquals(entries.map { it.toSource() }, operations.selected.value)
        composeTestRule.onNodeWithText("ZIP 만들기").assertIsDisplayed()
        composeTestRule.onNodeWithText("holiday").assertIsDisplayed()
    }

    @Test
    fun switchingToAnotherTab_endsTheSelection() {
        var tab by mutableStateOf(MediaKind.VIDEO)
        composeTestRule.setContent { key(tab) { Grid() } }
        selectBoth()

        tab = MediaKind.AUDIO
        composeTestRule.waitForIdle()

        assertFalse(operations.selectionMode.value)
        assertEquals(0, operations.selected.value.size)
    }
}
