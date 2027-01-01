package com.doggy.clip_manager.feature.trash

import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
class TrashOpenedDuringDeleteTest {

    @get:Rule(order = 0)
    val originals = TemporaryFolder()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var operations: OperationViewModel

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

    private fun tap(text: String) {
        compose.onNodeWithText(text).performClick()
    }

    private fun countInConfirmation(): Int = (1..FILES).first { compose.onAllNodesWithText("${it}개를 완전히 지웁니다. 되돌릴 수 없습니다.").fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun emptyingTheTrashOpenedDuringAHiddenDelete_removesTheNumberItAskedAbout() {
        showHost()
        val files = (1..FILES).map { originals.newFile("$it.txt").apply { writeText("text $it") } }
        compose.runOnUiThread {
            operations.delete(files.map { FileOperationSource.Local(it) }, offerUndo = true)
            operations.hideTransfer()
        }
        compose.waitRunningMain(TIMEOUT_MS) { (operations.transfer.value?.filesDone ?: FILES) >= 3 }
        compose.runOnUiThread { operations.openTrash() }
        awaitIdle()
        compose.waitRunningMain(TIMEOUT_MS) { operations.trashEntries.value.isNotEmpty() }
        fun inTrash() = File(Environment.getExternalStorageDirectory(), ".clip_trash").listFiles().orEmpty().count { it.isFile && it.readText().startsWith("text ") }
        val before = inTrash()

        tap("비우기")
        val asked = countInConfirmation()
        tap("비우기")
        awaitIdle()

        assertEquals("the dialog asked about $asked of $before files", before - asked, inTrash())
    }

    private companion object {
        const val TIMEOUT_MS = 30_000L
        const val FILES = 150
    }
}
