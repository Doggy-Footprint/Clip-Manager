package com.doggy.clip_manager.feature.browser

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.core.content.IntentCompat
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BrowserScreenSelectionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private lateinit var operations: OperationViewModel
    private lateinit var entryA: File
    private lateinit var entryB: File
    private lateinit var document: File
    private lateinit var uiState: BrowserUiState.Success

    @Before
    fun setUp() {
        val archives = ArchiveRepository()
        val trash = TrashRepository(context, archives) { System.currentTimeMillis() }
        operations = OperationViewModel(FileOperationRepository(context, archives), trash)

        val dir = tempFolder.newFolder("browser-root")
        entryA = File(dir, "a.mp4").apply { writeBytes(ByteArray(1)) }
        entryB = File(dir, "b.mp4").apply { writeBytes(ByteArray(1)) }
        document = File(dir, "notes.docx").apply { writeBytes(ByteArray(1)) }
        uiState = BrowserUiState.Success(
            currentDir = dir,
            root = dir,
            entries = listOf(
                FileEntry(entryA, isDirectory = false, isVideo = true),
                FileEntry(entryB, isDirectory = false, isVideo = true),
                FileEntry(document, isDirectory = false, isVideo = false),
            ),
        )

        composeTestRule.setContent {
            BrowserScreen(
                uiState = uiState,
                permissionGranted = true,
                onRequestPermission = {},
                onEntryClick = {},
                onNavigateUp = {},
                operations = operations,
            )
        }
    }

    @Test
    fun selectButton_entersSelectionMode() {
        composeTestRule.onNodeWithText("선택").performClick()
        composeTestRule.waitForIdle()

        assertTrue(operations.selectionMode.value)
        composeTestRule.onNodeWithText("선택 해제 (0)").assertIsEnabled()
    }

    @Test
    fun tappingItems_togglesSelectionCount() {
        composeTestRule.onNodeWithText("선택").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(entryA.name).performClick()
        composeTestRule.onNodeWithText(entryB.name).performClick()
        composeTestRule.waitForIdle()

        assertEquals(2, operations.selected.value.size)
        composeTestRule.onNodeWithText("선택 해제 (2)").assertIsEnabled()
    }

    @Test
    fun clearButton_deselectsAndExitsSelectionMode() {
        composeTestRule.onNodeWithText("선택").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(entryA.name).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("선택 해제 (1)").performClick()
        composeTestRule.waitForIdle()

        assertEquals(0, operations.selected.value.size)
        assertTrue(!operations.selectionMode.value)
        composeTestRule.onNodeWithText("선택").assertIsEnabled()
    }

    @Test
    fun leaveScreen_clearsSelection() {
        composeTestRule.onNodeWithText("선택").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(entryA.name).performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, operations.selected.value.size)

        composeTestRule.runOnUiThread { operations.leaveScreen() }
        composeTestRule.waitForIdle()

        assertTrue(!operations.selectionMode.value)
        assertEquals(0, operations.selected.value.size)
    }

    @Test
    fun emptySelection_disablesBottomBarActions() {
        composeTestRule.onNodeWithText("선택").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("복사").assertIsNotEnabled()
        composeTestRule.onNodeWithText("이동").assertIsNotEnabled()
        composeTestRule.onNodeWithContentDescription("더보기").assertIsNotEnabled()
        composeTestRule.onNodeWithText("삭제").assertIsNotEnabled()
    }

    @Test
    fun longClickItem_startsSelectionWithThatRowSelected() {
        composeTestRule.onNodeWithText(entryA.name).performTouchInput { longClick() }
        composeTestRule.waitForIdle()

        assertTrue(operations.selectionMode.value)
        assertEquals(listOf(FileOperationSource.Local(entryA)), operations.selected.value)
        composeTestRule.onNodeWithText("선택 해제 (1)").assertIsDisplayed()
        composeTestRule.onNodeWithText("이름 바꾸기").assertDoesNotExist()
    }

    @Test
    fun longClickItem_selectsAFileWithNoViewer() {
        composeTestRule.onNodeWithText(document.name).performTouchInput { longClick() }
        composeTestRule.waitForIdle()

        assertEquals(listOf(FileOperationSource.Local(document)), operations.selected.value)
    }

    @Test
    fun selectAll_selectsEveryRow() {
        composeTestRule.onNodeWithText(entryA.name).performTouchInput { longClick() }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("전체 선택").performClick()
        composeTestRule.waitForIdle()

        assertEquals(
            listOf(entryA, entryB, document).map { FileOperationSource.Local(it) },
            operations.selected.value,
        )
        composeTestRule.onNodeWithText("선택 해제 (3)").assertIsDisplayed()
    }

    private fun chooseFromRowMenu(row: File, label: String) {
        composeTestRule.onNodeWithContentDescription("${row.name} 메뉴").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasText(label) and hasAnyAncestor(isPopup())).performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun rowMenuCopy_onTheLongPressedRow_stagesThatRowAsACopy() {
        composeTestRule.onNodeWithText(entryA.name).performTouchInput { longClick() }
        composeTestRule.waitForIdle()

        chooseFromRowMenu(entryA, "복사")

        assertEquals(listOf(FileOperationSource.Local(entryA)), operations.staged.value)
        assertFalse(operations.stagedMove.value)
        assertFalse(operations.selectionMode.value)
        composeTestRule.onNodeWithText("복사할 항목 1개").assertIsDisplayed()
        composeTestRule.onNodeWithText("여기에 복사").assertIsDisplayed()
    }

    @Test
    fun pasteBarCancel_dropsTheStagedCopyAndTheBar() {
        composeTestRule.onNodeWithText(entryA.name).performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        chooseFromRowMenu(entryA, "복사")

        composeTestRule.onNodeWithText("취소").performClick()
        composeTestRule.waitForIdle()

        assertEquals(emptyList<FileOperationSource>(), operations.staged.value)
        composeTestRule.onNodeWithText("여기에 복사").assertDoesNotExist()
    }

    @Test
    fun rowMenuMove_whileOtherRowsAreSelected_stagesOnlyThatRowAsAMove() {
        composeTestRule.onNodeWithText(entryA.name).performTouchInput { longClick() }
        composeTestRule.onNodeWithText(entryB.name).performClick()
        composeTestRule.waitForIdle()

        chooseFromRowMenu(document, "이동")

        assertEquals(listOf(FileOperationSource.Local(document)), operations.staged.value)
        assertTrue(operations.stagedMove.value)
        assertFalse(operations.selectionMode.value)
    }

    private fun displayName(uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }

    @Test
    fun share_handsEverySelectedFileToTheShareSheet() {
        composeTestRule.onNodeWithText(entryA.name).performTouchInput { longClick() }
        composeTestRule.onNodeWithText(entryB.name).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("공유").assertIsEnabled().performClick()

        val app = context as Application
        composeTestRule.waitRunningMain(5_000) { shadowOf(app).peekNextStartedActivity() != null }
        val chooser = checkNotNull(shadowOf(app).nextStartedActivity)
        val target = checkNotNull(IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java))
        assertEquals(Intent.ACTION_SEND_MULTIPLE, target.action)
        val streams = checkNotNull(IntentCompat.getParcelableArrayListExtra(target, Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals(listOf(entryA.name, entryB.name), streams.map(::displayName))
    }
}
