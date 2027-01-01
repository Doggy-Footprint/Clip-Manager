package com.doggy.clip_manager.feature.browser

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.assertAboveKeyboard
import com.doggy.clip_manager.core.testing.compose.showKeyboardUnderDialog
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class BatchRenameHostTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var root: File
    private lateinit var harness: RenameHarness
    private lateinit var operations: OperationViewModel
    private lateinit var files: List<File>

    @Before
    fun fillTheFolder() {
        root = tempFolder.newFolder("0")
        harness = RenameHarness(root)
        files = listOf("a.mp4", "b.mp4").map { name -> File(root, name).apply { writeText(name) } }
        val context: Context = ApplicationProvider.getApplicationContext()
        operations = OperationViewModel(harness.repository(), TrashRepository(context, ArchiveRepository()) { 0L })
    }

    private fun showHost(onMove: suspend (Int) -> Unit = {}): BatchRenameViewModel {
        val renames = BatchRenameViewModel(harness.renamer(onMove = onMove), harness.repository(), TestDirFileRepository(root, harness.volumes))
        composeTestRule.setContent { BatchRenameHost(renames, operations) }
        composeTestRule.waitForIdle()
        return renames
    }

    private fun askFor(renames: BatchRenameViewModel) {
        composeTestRule.runOnUiThread {
            operations.selectAll(files.map { FileOperationSource.Local(it) })
            renames.ask(files)
        }
        awaitText("2개 이름이 바뀝니다")
    }

    private fun shows(text: String): Boolean = composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun awaitText(text: String) = composeTestRule.waitRunningMain(5_000) { shows(text) }

    @Test
    fun apply_renamesTheFilesAsPreviewedAndEndsTheSelection() {
        askFor(showHost())
        composeTestRule.onNodeWithText("앞에 붙이기").performClick()
        composeTestRule.onNodeWithTag("renameText").performTextReplacement("trip-")
        composeTestRule.waitRunningMain(5_000) { shows("→ trip-a.mp4") && shows("→ trip-b.mp4") }

        composeTestRule.onNodeWithText("바꾸기").assertIsEnabled().performClick()

        composeTestRule.waitRunningMain(5_000) { !shows("바꾸기") && operations.shellMessage.value != null }
        assertEquals(mapOf("trip-a.mp4" to "a.mp4", "trip-b.mp4" to "b.mp4"), root.contents())
        assertEquals("2개 이름을 바꿨습니다", operations.shellMessage.value)
        assertFalse(operations.selectionMode.value)
        assertEquals(1, operations.refreshTick.value)
    }

    @Test
    fun whileFilesAreDeleted_nothingCanBeRenamed() {
        val goOn = CountDownLatch(1)
        operations = OperationViewModel(
            harness.repository(),
            TrashRepository(ApplicationProvider.getApplicationContext<Context>(), ArchiveRepository()) { goOn.await(5, TimeUnit.SECONDS).let { 0L } },
        )
        val renames = showHost()
        askFor(renames)
        composeTestRule.onNodeWithText("앞에 붙이기").performClick()
        composeTestRule.onNodeWithTag("renameText").performTextReplacement("trip-")
        composeTestRule.waitRunningMain(5_000) { renames.applicable }

        composeTestRule.runOnUiThread { operations.delete(listOf(FileOperationSource.Local(files.first()))) }
        composeTestRule.onNodeWithText("바꾸기").assertIsNotEnabled()

        goOn.countDown()
        composeTestRule.waitRunningMain(5_000) { !operations.busy.value }
        composeTestRule.onNodeWithText("바꾸기").assertIsEnabled()
    }

    @Test
    fun manyFiles_leaveTheButtonsAboveTheKeyboard() {
        val many = (10..39).map { File(root, "clip_$it.mp4").apply { writeText(name) } }
        val renames = showHost()
        composeTestRule.runOnUiThread { renames.ask(many) }
        awaitText("30개 이름이 바뀝니다")

        composeTestRule.showKeyboardUnderDialog(300.dp)

        listOf("바꾸기", "취소").forEach { composeTestRule.assertAboveKeyboard(composeTestRule.onNodeWithText(it).assertIsDisplayed(), 300.dp) }
    }

    @Test
    fun apply_staysDisabledWhileANameIsTakenOutsideTheSelection() {
        File(root, "file_002.mp4").writeText("taken")
        val renames = showHost()
        composeTestRule.runOnUiThread { renames.ask(files) }

        awaitText("쓸 수 없는 이름이 1개 있습니다")
        composeTestRule.onNodeWithText("바꾸기").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("renameFirstNumber").performTextReplacement("3")

        awaitText("2개 이름이 바뀝니다")
        composeTestRule.onNodeWithText("바꾸기").assertIsEnabled()
    }

    @Test
    fun cancel_whileRenaming_putsTheNamesBackAndSaysSo() {
        val reached = CompletableDeferred<Unit>()
        val released = CompletableDeferred<Unit>()
        askFor(
            showHost {
                if (it == 1) {
                    reached.complete(Unit)
                    released.await()
                }
            },
        )
        composeTestRule.onNodeWithText("바꾸기").performClick()
        composeTestRule.waitRunningMain(5_000) { reached.isCompleted && shows("이름 바꾸는 중 0/2") }

        composeTestRule.onNodeWithText("취소").performClick()
        released.complete(Unit)

        awaitText("취소했습니다. 원래 이름으로 되돌렸습니다")
        assertEquals(mapOf("a.mp4" to "a.mp4", "b.mp4" to "b.mp4"), root.contents())
        assertTrue(operations.selectionMode.value)
        awaitText("바꾸기")
    }

    @Test
    fun apply_thatFails_keepsTheDialogWithTheNameOfTheFile() {
        askFor(showHost { if (it == 1) File(root, "file_002.mp4").writeText("foreign") })

        composeTestRule.onNodeWithText("바꾸기").performClick()

        awaitText("‘b.mp4’ 이름을 바꾸지 못해 모두 되돌렸습니다")
        assertEquals(mapOf("a.mp4" to "a.mp4", "b.mp4" to "b.mp4", "file_002.mp4" to "foreign"), root.contents())
    }

    @Test
    fun hostThatAppearsAfterAKilledRename_putsTheNamesBackAndReloadsTheLists() {
        val reached = CompletableDeferred<Unit>()
        val doomed = harness.renamer {
            reached.complete(Unit)
            awaitCancellation()
        }
        CoroutineScope(Dispatchers.IO).launch { doomed.rename(listOf(NewName(files[0], "b.mp4"), NewName(files[1], "a.mp4"))) }
        runBlocking { reached.await() }

        showHost()

        composeTestRule.waitRunningMain(5_000) { operations.refreshTick.value == 1 }
        assertEquals(mapOf("a.mp4" to "a.mp4", "b.mp4" to "b.mp4"), root.contents())
        assertEquals("중단된 이름 바꾸기를 되돌렸습니다", operations.shellMessage.value)
    }

    @Test
    fun action_isOfferedForSeveralLocalFilesOnly() = runBlocking {
        val action = BatchRenameAction()
        val local = files.map { FileOperationSource.Local(it) }

        assertTrue(action.appliesTo(local))
        assertFalse(action.appliesTo(local.take(1)))
        assertFalse(action.appliesTo(local + FileOperationSource.Archived(File(root, "c.zip"), "d.txt")))
        assertFalse(action.appliesTo(local + FileOperationSource.Content("content://media/1", "e.mp4")))
    }
}
