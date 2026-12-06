package com.doggy.clip_manager.core.operation

import android.content.Context
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.ConflictPolicy
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.OperationDestination
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.util.awaitRunningMain
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OperationViewModelTest {

    @get:Rule
    val viewModels = EndViewModelsRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()

    private lateinit var destinationDir: File
    private lateinit var sourceFiles: Map<String, File>
    private lateinit var viewModel: OperationViewModel

    private val existingContent = mapOf(
        "a.txt" to "existing-a",
        "b.txt" to "existing-b",
        "c.txt" to "existing-c",
    )
    private val newContent = mapOf(
        "a.txt" to "new-a",
        "b.txt" to "new-b",
        "c.txt" to "new-c",
    )

    @Before
    fun setUp() {
        val sourceDir = tempFolder.newFolder("sources")
        destinationDir = tempFolder.newFolder("destination")
        existingContent.forEach { (name, content) -> File(destinationDir, name).writeText(content) }
        sourceFiles = newContent.mapValues { (name, content) -> File(sourceDir, name).apply { writeText(content) } }

        val repository = FileOperationRepository(context, archives)
        val trash = TrashRepository(context, archives) { System.currentTimeMillis() }
        viewModel = viewModels.track(OperationViewModel(repository, trash))

        viewModel.enterSelection()
        sourceFiles.values.forEach { viewModel.toggle(FileOperationSource.Local(it)) }
        viewModel.stage(move = false)
    }

    @Test
    fun paste_onANameConflict_promptsForOneOfTheStagedSources() {
        viewModel.paste(OperationDestination.Directory(destinationDir))

        awaitRunningMain(TIMEOUT_MS) { viewModel.conflict.value != null }

        assertTrue("conflicting source must be one of the staged sources", sourceFiles.values.any {
            (viewModel.conflict.value as? FileOperationSource.Local)?.file == it
        })
    }

    @Test
    fun resolveConflict_skipWithApplyRemaining_persistsAcrossRemainingConflicts() {
        viewModel.paste(OperationDestination.Directory(destinationDir))
        awaitRunningMain(TIMEOUT_MS) { viewModel.conflict.value != null }

        viewModel.resolveConflict(ConflictPolicy.SKIP, applyRemaining = true)

        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value && viewModel.conflict.value == null }
        existingContent.forEach { (name, content) ->
            assertEquals("skip must leave the existing destination file untouched", content, File(destinationDir, name).readText())
        }
    }

    @Test
    fun resolveConflict_autoRenameWithApplyRemaining_persistsAcrossRemainingConflicts() {
        viewModel.paste(OperationDestination.Directory(destinationDir))
        awaitRunningMain(TIMEOUT_MS) { viewModel.conflict.value != null }

        viewModel.resolveConflict(ConflictPolicy.AUTO_RENAME, applyRemaining = true)

        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value && viewModel.conflict.value == null }
        existingContent.forEach { (name, content) ->
            assertEquals("auto-rename must not overwrite the existing file", content, File(destinationDir, name).readText())
        }
        val renamedFiles = destinationDir.listFiles().orEmpty().filter { it.name !in existingContent.keys }
        assertEquals(
            "all three conflicting sources must have been auto-renamed without further prompts",
            3,
            renamedFiles.size,
        )
        assertEquals(newContent.values.sorted(), renamedFiles.map { it.readText() }.sorted())
    }

    @Test
    fun resolveConflict_replace_doesNotApplyToRemainingConflicts() {
        viewModel.paste(OperationDestination.Directory(destinationDir))
        awaitRunningMain(TIMEOUT_MS) { viewModel.conflict.value != null }
        val firstConflictSource = viewModel.conflict.value

        viewModel.resolveConflict(ConflictPolicy.REPLACE, applyRemaining = true)

        awaitRunningMain(TIMEOUT_MS) { viewModel.conflict.value != null && viewModel.conflict.value != firstConflictSource }
        assertTrue(
            "a second, distinct conflict prompt is required after REPLACE despite applyRemaining=true",
            viewModel.conflict.value != firstConflictSource,
        )
    }

    @Test
    fun cancelConflict_leavesRemainingSourcesUnprocessedAndNothingOverwritten() {
        viewModel.paste(OperationDestination.Directory(destinationDir))
        awaitRunningMain(TIMEOUT_MS) { viewModel.conflict.value != null }

        viewModel.cancelConflict()

        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value }
        assertNull("conflict dialog must be dismissed", viewModel.conflict.value)
        existingContent.forEach { (name, content) ->
            assertEquals("cancel must not overwrite any destination file", content, File(destinationDir, name).readText())
        }
    }

    @Test
    fun cancelConflict_endsThePasteAndSaysItWasCancelled() {
        viewModel.paste(OperationDestination.Directory(destinationDir))
        awaitRunningMain(TIMEOUT_MS) { viewModel.conflict.value != null }

        viewModel.cancelConflict()

        assertTrue("message=${viewModel.message.value}", viewModel.message.value.orEmpty().contains("취소"))
        assertEquals(emptyList<FileOperationSource>(), viewModel.staged.value)
        assertFalse(viewModel.busy.value)
    }

    @Test
    fun paste_takesTheStagedSourcesSoThePasteBarLeavesWhileItRuns() {
        viewModel.paste(OperationDestination.Directory(destinationDir))

        assertEquals(emptyList<FileOperationSource>(), viewModel.staged.value)
    }

    @Test
    fun cancelStage_dropsTheStagedSourcesWithoutPasting() {
        viewModel.cancelStage()

        assertEquals(emptyList<FileOperationSource>(), viewModel.staged.value)
        viewModel.paste(OperationDestination.Directory(destinationDir))
        assertNull(viewModel.conflict.value)
        assertEquals(existingContent.keys, destinationDir.list().orEmpty().toSet())
    }

    @After
    fun tearDownConsentProvider() {
        TestConsentContentProvider.reset()
    }

    private fun newConsentViewModel(): OperationViewModel {
        val repository = FileOperationRepository(context, archives)
        val trash = TrashRepository(context, archives) { System.currentTimeMillis() }
        return viewModels.track(OperationViewModel(repository, trash))
    }

    @Test
    fun delete_consentGranted_retriesAndSucceeds() {
        Robolectric.buildContentProvider(TestConsentContentProvider::class.java).create(TestConsentContentProvider.AUTHORITY)
        TestConsentContentProvider.alwaysDenied = false
        val uri = TestConsentContentProvider.register("granted-1", "consent-payload".toByteArray())
        val consentViewModel = newConsentViewModel()

        consentViewModel.delete(listOf(FileOperationSource.Content(uri.toString(), "granted.bin")))
        awaitRunningMain(TIMEOUT_MS) { consentViewModel.consentRequest.value != null }

        consentViewModel.onConsentResult(granted = true)

        awaitRunningMain(TIMEOUT_MS) { consentViewModel.consentRequest.value == null && !consentViewModel.busy.value }
        assertFalse("the delete must have been retried and succeeded after consent", TestConsentContentProvider.stillPresent("granted-1"))
    }

    @Test
    fun delete_consentDenied_failsAndKeepsSource() {
        Robolectric.buildContentProvider(TestConsentContentProvider::class.java).create(TestConsentContentProvider.AUTHORITY)
        TestConsentContentProvider.alwaysDenied = true
        val uri = TestConsentContentProvider.register("denied-1", "consent-payload".toByteArray())
        val consentViewModel = newConsentViewModel()

        consentViewModel.delete(listOf(FileOperationSource.Content(uri.toString(), "denied.bin")))
        awaitRunningMain(TIMEOUT_MS) { consentViewModel.consentRequest.value != null }

        consentViewModel.onConsentResult(granted = false)

        awaitRunningMain(TIMEOUT_MS) { consentViewModel.consentRequest.value == null && !consentViewModel.busy.value }
        assertTrue("a denied consent must be reported as a failure/message, not silently dropped", consentViewModel.message.value != null)
        assertTrue("the source must be kept when consent is denied", TestConsentContentProvider.stillPresent("denied-1"))
    }

    @Test
    fun delete_ofAContentFileOfferingUndo_thenUndo_bringsTheFileBack() {
        Robolectric.buildContentProvider(TestConsentContentProvider::class.java).create(TestConsentContentProvider.AUTHORITY)
        val uri = TestConsentContentProvider.register("undo-1", "photo-bytes".toByteArray())
        val consentViewModel = newConsentViewModel()

        consentViewModel.delete(listOf(FileOperationSource.Content(uri.toString(), "photo.jpg")), offerUndo = true)
        awaitRunningMain(TIMEOUT_MS) { consentViewModel.consentRequest.value != null }
        consentViewModel.onConsentResult(granted = true)
        awaitRunningMain(TIMEOUT_MS) { consentViewModel.undoableTrash.value.isNotEmpty() && !consentViewModel.busy.value }

        assertEquals(listOf("photo.jpg"), consentViewModel.undoableTrash.value.map { it.name })
        consentViewModel.undoTrash(consentViewModel.undoableTrash.value)
        val restored = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "photo.jpg")
        awaitRunningMain(TIMEOUT_MS) { restored.exists() && !consentViewModel.busy.value }

        assertEquals("photo-bytes", restored.readText())
        assertNull(consentViewModel.message.value)
    }

    private fun stageContentMove(consentViewModel: OperationViewModel, id: String, name: String, text: String) {
        Robolectric.buildContentProvider(TestConsentContentProvider::class.java).create(TestConsentContentProvider.AUTHORITY)
        val uri = TestConsentContentProvider.register(id, text.toByteArray())
        consentViewModel.enterSelection()
        consentViewModel.toggle(FileOperationSource.Content(uri.toString(), name))
        consentViewModel.stage(move = true)
    }

    private fun copiesOf(text: String): List<String> = destinationDir.listFiles().orEmpty().filter { it.readText() == text }.map { it.name }

    @Test
    fun paste_moveRenamedAroundAnExistingFile_keepsThatFileAfterConsent() {
        val consentViewModel = newConsentViewModel()
        stageContentMove(consentViewModel, "moved-1", "a.txt", "moved-a")
        consentViewModel.paste(OperationDestination.Directory(destinationDir))
        awaitRunningMain(TIMEOUT_MS) { consentViewModel.conflict.value != null }

        consentViewModel.resolveConflict(ConflictPolicy.AUTO_RENAME, applyRemaining = false)
        awaitRunningMain(TIMEOUT_MS) { consentViewModel.consentRequest.value != null }
        consentViewModel.onConsentResult(granted = true)

        awaitRunningMain(TIMEOUT_MS) { consentViewModel.message.value != null }
        assertEquals("the user's own a.txt must survive the retry", "existing-a", File(destinationDir, "a.txt").readText())
        assertEquals("the move must land exactly once", 1, copiesOf("moved-a").size)
        assertFalse("the source must be gone once consent is given", TestConsentContentProvider.stillPresent("moved-1"))
    }

    @Test
    fun paste_moveToAFreeName_finishesAfterConsentWithoutAPrompt() {
        val consentViewModel = newConsentViewModel()
        stageContentMove(consentViewModel, "moved-2", "fresh.txt", "moved-fresh")
        consentViewModel.paste(OperationDestination.Directory(destinationDir))
        awaitRunningMain(TIMEOUT_MS) { consentViewModel.consentRequest.value != null }

        consentViewModel.onConsentResult(granted = true)

        awaitRunningMain(TIMEOUT_MS) { consentViewModel.message.value != null }
        assertNull("the retry must not ask about the copy it already made", consentViewModel.conflict.value)
        assertEquals(listOf("fresh.txt"), copiesOf("moved-fresh"))
        assertFalse("the source must be gone once consent is given", TestConsentContentProvider.stillPresent("moved-2"))
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
