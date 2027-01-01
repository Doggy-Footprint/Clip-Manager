package com.doggy.clip_manager.feature.trash

import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.viewmodel.compose.viewModel
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrashDialogHostTest {

    @get:Rule(order = 0)
    val originals = TemporaryFolder()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var operations: OperationViewModel

    @Before
    fun openTheTrashOfThreeFiles() {
        showHost()
        val files = listOf("a.txt", "b.txt", "c.txt").map { name -> originals.newFile(name).apply { writeText(name) } }
        compose.runOnUiThread { operations.delete(files.map { FileOperationSource.Local(it) }) }
        awaitIdle()
        openTrash()
    }

    private fun showHost() {
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                operations = viewModel {
                    val context = activity.applicationContext
                    val archives = ArchiveRepository()
                    val trash = TrashRepository(context, archives) { System.currentTimeMillis() }
                    OperationViewModel(FileOperationRepository(context, archives), trash)
                }
                TrashDialogHost(operations)
            }
        }
        compose.waitForIdle()
    }

    private fun awaitIdle() = compose.waitRunningMain(TIMEOUT_MS) { !operations.busy.value }

    private fun openTrash() {
        compose.runOnUiThread { operations.openTrash() }
        compose.waitRunningMain(TIMEOUT_MS) { compose.onAllNodesWithText("a.txt").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun tap(text: String) {
        compose.onNodeWithText(text).performClick()
    }

    private fun hiddenFiles() = File(Environment.getExternalStorageDirectory(), ".clip_trash").listFiles().orEmpty()
        .filter { it.isFile && it.readText() in setOf("a.txt", "b.txt", "c.txt") }
        .map { it.readText() }
        .toSet()

    @Test
    fun theChoice_survivesRotation() {
        tap("a.txt")
        tap("c.txt")

        compose.activityRule.scenario.recreate()
        showHost()

        compose.onNodeWithText("a.txt").assertIsOn()
        compose.onNodeWithText("b.txt").assertIsOff()
        compose.onNodeWithText("복원 (2)").assertIsDisplayed()
    }

    @Test
    fun theChoice_endsWhenTheTrashIsClosed() {
        tap("a.txt")

        tap("닫기")
        compose.waitForIdle()
        openTrash()

        compose.onNodeWithText("a.txt").assertIsOff()
    }

    @Test
    fun restore_putsTheChosenFilesBackAndLeavesTheRestUnchosen() {
        tap("a.txt")
        tap("b.txt")

        tap("복원 (2)")
        awaitIdle()

        assertEquals(setOf("a.txt", "b.txt"), originals.root.list().orEmpty().toSet())
        compose.onNodeWithText("a.txt").assertDoesNotExist()
        compose.onNodeWithText("c.txt").assertIsOff()
        compose.onNodeWithText("복원 (0)").assertIsDisplayed()
    }

    @Test
    fun permanentDelete_removesTheChosenFilesFromTheDiskAndNoOthers() {
        tap("a.txt")
        tap("c.txt")

        tap("영구 삭제 (2)")
        tap("영구 삭제")
        awaitIdle()

        assertEquals(setOf("b.txt"), hiddenFiles())
        compose.onNodeWithText("b.txt").assertIsOff()
        compose.onNodeWithText("c.txt").assertDoesNotExist()
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
