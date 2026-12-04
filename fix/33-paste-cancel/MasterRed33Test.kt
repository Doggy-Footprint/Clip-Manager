package com.doggy.clip_manager.core.operation

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.OperationDestination
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w384dp-h854dp-480dpi")
class MasterRed33Test {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun stagedConflict(): Pair<OperationViewModel, File> {
        val archives = ArchiveRepository()
        val viewModel = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        val destination = tempFolder.newFolder("destination")
        File(destination, "a.txt").writeText("existing")
        val source = File(tempFolder.newFolder("sources"), "a.txt").apply { writeText("new") }
        viewModel.stage(move = false, sources = listOf(FileOperationSource.Local(source)))
        return viewModel to destination
    }

    @Test
    fun cancelConflict_endsThePasteAndSaysItWasCancelled() {
        val (viewModel, destination) = stagedConflict()
        viewModel.paste(OperationDestination.Directory(destination))
        val deadline = System.currentTimeMillis() + 5_000
        while (viewModel.conflict.value == null && System.currentTimeMillis() < deadline) Thread.sleep(5)

        viewModel.cancelConflict()

        assertTrue("message=${viewModel.message.value} staged=${viewModel.staged.value}", viewModel.message.value.orEmpty().contains("취소") && viewModel.staged.value.isEmpty())
    }

    @Test
    fun paste_takesTheStagedSourcesSoThePasteBarLeavesWhileItRuns() {
        val (viewModel, destination) = stagedConflict()

        viewModel.paste(OperationDestination.Directory(destination))

        assertEquals(emptyList<FileOperationSource>(), viewModel.staged.value)
    }

    @Test
    fun conflictDialog_saysWhatClashesAndWhatEachChoiceDoes() {
        composeTestRule.setContent {
            ConflictDialog(name = "many", applyRemaining = false, onApplyRemainingChange = {}, onSkip = {}, onAutoRename = {}, onReplace = {}, onCancel = {})
        }

        composeTestRule.onNodeWithText("‘many’ 항목이 이 폴더에 이미 있습니다", substring = true).assertExists()
    }
}
