package com.doggy.clip_manager.core.operation

import android.content.Context
import android.os.Environment
import android.os.Process
import android.os.storage.StorageManager
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashEntry
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.util.awaitRunningMain
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.StorageVolumeBuilder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OperationViewModelTrashTest {

    @get:Rule
    val viewModels = EndViewModelsRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()
    private val viewModel by lazy {
        val trash = TrashRepository(context, archives) { System.currentTimeMillis() }
        viewModels.track(OperationViewModel(FileOperationRepository(context, archives), trash))
    }
    private val trashDir: File get() = File(Environment.getExternalStorageDirectory(), ".clip_trash")

    private fun awaitIdle() = awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value }

    private fun openTrashOf(vararg names: String): Map<String, TrashEntry> {
        val files = names.map { tempFolder.newFile(it).apply { writeText(it) } }
        viewModel.delete(files.map { FileOperationSource.Local(it) })
        awaitIdle()
        viewModel.openTrash()
        awaitRunningMain(TIMEOUT_MS) { viewModel.trashEntries.value.size == names.size && viewModel.trashEntries.value.all { it.sizeBytes != null } }
        return viewModel.trashEntries.value.associateBy { it.name }
    }

    private fun listedNames() = viewModel.trashEntries.value.map { it.name }

    @Test
    fun openTrash_showsTheSizeOfEveryEntry() {
        val entries = openTrashOf("four", "sixsix")

        assertEquals(listOf(4L, 6L), listOf("four", "sixsix").map { entries.getValue(it).sizeBytes })
    }

    @Test
    fun restore_ofSeveralEntries_bringsBackOnlyThose() {
        val entries = openTrashOf("a.txt", "b.txt", "c.txt")

        viewModel.restore(listOf("a.txt", "b.txt").map { entries.getValue(it).id })
        awaitIdle()

        assertEquals(setOf("a.txt", "b.txt"), tempFolder.root.list().orEmpty().toSet())
        assertEquals(listOf("c.txt"), listedNames())
        assertNull(viewModel.shellMessage.value)
    }

    @Test
    fun restore_whenSomeEntriesFail_keepsThemListedAndCountsThemInOneMessage() {
        val entries = openTrashOf("a.txt", "b.txt", "c.txt")
        listOf("a.txt", "c.txt").forEach { File(trashDir, entries.getValue(it).id).delete() }

        viewModel.restore(entries.values.map { it.id })
        awaitIdle()

        assertEquals("3개 중 2개를 복원하지 못했습니다: 복원할 파일이 없습니다", viewModel.shellMessage.value)
        assertEquals(listOf("a.txt", "c.txt"), listedNames())
        assertTrue(File(tempFolder.root, "b.txt").exists())
    }

    private fun mountCard(): File {
        val card = tempFolder.newFolder("1A2B-3C4D")
        val volume = StorageVolumeBuilder("public:179,1", card, "SD 카드", Process.myUserHandle(), Environment.MEDIA_MOUNTED)
            .setIsPrimary(false)
            .setIsRemovable(true)
            .build()
        shadowOf(context.getSystemService(StorageManager::class.java)).addStorageVolume(volume)
        return card
    }

    private fun awaitListed(count: Int) = awaitRunningMain(TIMEOUT_MS) { viewModel.trashEntries.value.size == count }

    @Test
    fun restore_ofATrashCopiedToACard_saysWhichFolderTheFileWentTo() {
        openTrashOf("a.txt")
        val card = mountCard()
        trashDir.copyRecursively(File(card, ".clip_trash"))
        val id = viewModel.trashEntries.value.single().id

        viewModel.restore(listOf(id))
        awaitIdle()
        assertNull(viewModel.shellMessage.value)
        viewModel.restore(listOf(id))
        awaitIdle()

        assertEquals("원래 폴더 대신 ‘SD 카드/Download’ 폴더로 복원했습니다", viewModel.shellMessage.value)
        assertTrue(File(card, "Download/a.txt").exists())
    }

    @Test
    fun restore_ofFilesWhoseOldFolderIsUnknown_countsThemAndNamesTheFolder() {
        val entries = openTrashOf("a.txt", "b.txt", "c.txt")
        File(trashDir, "metadata.json").writeText("[")
        File(trashDir, entries.getValue("c.txt").id).delete()
        viewModel.openTrash()
        awaitListed(2)

        viewModel.restore(viewModel.trashEntries.value.map { it.id } + "unknown")
        awaitIdle()

        assertEquals(
            "3개 중 1개를 복원하지 못했습니다: 휴지통 항목을 찾을 수 없습니다. 2개는 원래 폴더 대신 ‘Download’ 폴더로 복원했습니다",
            viewModel.shellMessage.value,
        )
    }

    @Test
    fun deleteForever_removesOnlyTheChosenEntries() {
        val entries = openTrashOf("a.txt", "b.txt", "c.txt")

        viewModel.deleteForever(listOf("a.txt", "c.txt").map { entries.getValue(it).id })
        assertEquals(TransferKind.DELETE_FOREVER, viewModel.transferKind.value)
        awaitIdle()

        assertEquals(listOf("b.txt"), listedNames())
        assertFalse(File(trashDir, entries.getValue("a.txt").id).exists())
        assertNull(viewModel.shellMessage.value)
    }

    @Test
    fun deleteForever_ofATrashCopiedToACard_deletesTheListedItem_andListsTheCopyWithoutAComplaint() {
        openTrashOf("a.txt")
        val cardTrash = File(mountCard(), ".clip_trash").also { trashDir.copyRecursively(it) }
        val id = viewModel.trashEntries.value.single().id

        viewModel.deleteForever(listOf(id))
        awaitIdle()

        assertFalse(File(trashDir, id).exists())
        assertEquals("a.txt", File(cardTrash, id).readText())
        assertEquals(listOf("a.txt"), listedNames())
        assertNull(viewModel.shellMessage.value)
    }

    @Test
    fun deleteForever_whenAnEntryCannotBeDeleted_keepsItListedAndCountsIt() {
        val folder = tempFolder.newFolder("stuck").apply { File(this, "inside.txt").writeText("inside") }
        viewModel.delete(listOf(FileOperationSource.Local(folder)))
        awaitIdle()
        viewModel.openTrash()
        awaitRunningMain(TIMEOUT_MS) { viewModel.trashEntries.value.isNotEmpty() }
        val payload = File(trashDir, viewModel.trashEntries.value.single().id).apply { setWritable(false) }

        viewModel.deleteForever(listOf(payload.name))
        awaitIdle()
        payload.setWritable(true)

        assertEquals("1개를 완전히 삭제하지 못했습니다", viewModel.shellMessage.value)
        assertEquals(listOf("stuck"), listedNames())
    }

    @Test
    fun openTrash_whenTheTrashCannotBeRead_saysSoInsteadOfShowingItEmpty() {
        openTrashOf("a.txt")
        viewModel.closeTrash()
        val ledger = File(trashDir, "metadata.json").apply { setReadable(false) }

        viewModel.openTrash()
        awaitRunningMain(TIMEOUT_MS) { viewModel.shellMessage.value != null }
        ledger.setReadable(true)

        assertEquals("휴지통 목록을 읽지 못했습니다", viewModel.shellMessage.value)
        assertFalse(viewModel.showTrash.value)
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
