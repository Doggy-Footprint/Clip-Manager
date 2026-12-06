package com.doggy.clip_manager.feature.media_grid

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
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
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import java.util.zip.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class MediaGridSelectionShareZipTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private lateinit var operations: OperationViewModel
    private lateinit var zipDir: File
    private lateinit var fileA: File
    private lateinit var fileB: File

    @Before
    fun setUp() {
        val archives = ArchiveRepository()
        val trash = TrashRepository(context, archives) { System.currentTimeMillis() }
        operations = OperationViewModel(FileOperationRepository(context, archives), trash)

        val media = tempFolder.newFolder("Movies")
        fileA = File(media, "beach.mp4").apply { writeBytes(ByteArray(3)) }
        fileB = File(media, "city.mp4").apply { writeBytes(ByteArray(4)) }
        zipDir = tempFolder.newFolder("storage-root")

        val entries = listOf(fileA, fileB).mapIndexed { index, file ->
            MediaEntry(
                uri = "content://media/external/video/media/$index",
                filePath = file.path,
                displayName = file.name,
                kind = MediaKind.VIDEO,
                bucketName = "Movies",
                dateModifiedSeconds = 0,
                durationMs = null,
            )
        }
        composeTestRule.setContent {
            MediaGridScreen(
                uiState = MediaGridUiState.Success(entries),
                permissionGranted = true,
                onRequestPermission = {},
                onEntryClick = {},
                operations = operations,
                zipDir = zipDir,
            )
        }
    }

    private fun selectBoth() {
        composeTestRule.onNodeWithText(fileA.name).performTouchInput { longClick() }
        composeTestRule.onNodeWithText(fileB.name).performClick()
        composeTestRule.waitForIdle()
    }

    private fun displayName(uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }

    @Test
    fun share_handsEverySelectedFileToTheShareSheet() {
        selectBoth()

        composeTestRule.onNodeWithText("공유").assertIsEnabled().performClick()

        val app = context as Application
        composeTestRule.waitRunningMain(5_000) { shadowOf(app).peekNextStartedActivity() != null }
        val chooser = checkNotNull(shadowOf(app).nextStartedActivity)
        val target = checkNotNull(chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java))
        assertEquals(Intent.ACTION_SEND_MULTIPLE, target.action)
        val streams = checkNotNull(target.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals(listOf(fileA.name, fileB.name), streams.map(::displayName))
    }

    @Test
    fun zip_prefillsTheTabNameForSeveralItemsAndTheItemNameForOne() {
        selectBoth()
        composeTestRule.onNodeWithContentDescription("더보기").performClick()
        composeTestRule.onNodeWithText("ZIP").performClick()
        composeTestRule.onNodeWithText("ZIP 만들기").assertIsDisplayed()
        composeTestRule.onNodeWithText("동영상.zip").assertIsDisplayed()
        composeTestRule.onNodeWithText("취소").performClick()

        composeTestRule.onNodeWithText(fileB.name).performClick()
        composeTestRule.onNodeWithContentDescription("더보기").performClick()
        composeTestRule.onNodeWithText("ZIP").performClick()
        composeTestRule.onNodeWithText("beach.zip").assertIsDisplayed()
    }

    private fun submitShows(name: String, message: String) {
        composeTestRule.onNodeWithTag(ZIP_NAME_FIELD_TAG).performTextReplacement(name)
        composeTestRule.onNodeWithText("만들기").performClick()
        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodesWithText(message).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun zip_rejectsWhatTheBrowserRejectsWithTheSameMessage() {
        File(zipDir, "taken.zip").writeBytes(ByteArray(1))
        selectBoth()
        composeTestRule.onNodeWithContentDescription("더보기").performClick()
        composeTestRule.onNodeWithText("ZIP").performClick()

        submitShows("  ", "이름을 입력하세요")
        submitShows(".zip", "이름을 입력하세요")
        submitShows("a/b", "이름에 \" * / : < > ? \\ | 기호와 제어 문자를 쓸 수 없습니다")
        submitShows("가".repeat(84), "이름이 너무 깁니다")
        submitShows("taken", "같은 이름의 항목이 이미 있습니다")

        composeTestRule.onNodeWithText("ZIP 만들기").assertIsDisplayed()
        assertEquals(listOf("taken.zip"), zipDir.list()?.toList())
    }

    @Test
    fun zip_writesTheZipUnderTheChosenNameInTheStatedFolder() {
        selectBoth()
        composeTestRule.onNodeWithContentDescription("더보기").performClick()
        composeTestRule.onNodeWithText("ZIP").performClick()
        composeTestRule.onNodeWithText("${zipDir.path}에 저장됩니다").assertIsDisplayed()

        composeTestRule.onNodeWithTag(ZIP_NAME_FIELD_TAG).performTextReplacement("holiday")
        composeTestRule.onNodeWithText("만들기").performClick()

        val target = File(zipDir, "holiday.zip")
        composeTestRule.waitRunningMain(5_000) { target.exists() && !operations.busy.value }
        val names = ZipFile(target).use { zip -> zip.entries().toList().map { it.name } }
        assertEquals(listOf(fileA.name, fileB.name), names)
        composeTestRule.onNodeWithText("ZIP 만들기").assertDoesNotExist()
        assertFalse(operations.selectionMode.value)
    }
}
