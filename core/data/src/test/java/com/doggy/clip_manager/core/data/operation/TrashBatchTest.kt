package com.doggy.clip_manager.core.data.operation

import android.content.Context
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import kotlinx.coroutines.test.runTest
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
class TrashBatchTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val repository by lazy { TrashRepository(context, ArchiveRepository()) { 0L } }
    private val trashDir: File get() = File(Environment.getExternalStorageDirectory(), ".clip_trash")

    private fun file(name: String): File = tempFolder.newFile(name).apply { writeText(name) }

    private fun folderWithFiles(name: String): File =
        tempFolder.newFolder(name).apply { listOf("one.bin", "two.bin").forEach { File(this, it).writeBytes(ByteArray(300)) } }

    private suspend fun trashed(vararg sources: File): List<TrashEntry> =
        repository.delete(sources.map { FileOperationSource.Local(it) }).map { (it as TrashOutcome.Trashed).entry }

    private suspend fun listedNames(): List<String> = repository.list().map { it.name }

    private fun payloadOf(entry: TrashEntry) = File(trashDir, entry.id)

    @Test
    fun deleteForever_removesTheChosenItemsAndKeepsTheOthers() = runTest {
        val (first, folder, kept) = trashed(file("first.txt"), folderWithFiles("folder"), file("kept.txt"))

        assertEquals(2, repository.deleteForever(setOf(first.id, folder.id)).count { it.isSuccess })

        assertEquals(listOf("kept.txt"), listedNames())
        assertFalse(payloadOf(first).exists())
        assertFalse(payloadOf(folder).exists())
        assertEquals("kept.txt", repository.restore(kept.id).getOrThrow().readText())
    }

    @Test
    fun deleteForever_removesARowWhoseFileIsAlreadyGone() = runTest {
        val (gone) = trashed(file("gone.txt"))
        payloadOf(gone).delete()

        assertEquals(1, repository.deleteForever(setOf(gone.id)).count { it.isSuccess })

        assertEquals(emptyList<String>(), listedNames())
    }

    @Test
    fun deleteForever_ofAnItemThatIsNotInTheTrash_removesNothing() = runTest {
        trashed(file("kept.txt"))

        assertEquals(0, repository.deleteForever(setOf("unknown")).count { it.isSuccess })

        assertEquals(listOf("kept.txt"), listedNames())
    }

    @Test
    fun deleteForever_whenOneItemCannotBeDeleted_keepsItListedAndRemovesTheRest() = runTest {
        val (stuck, gone) = trashed(folderWithFiles("stuck"), file("gone.txt"))
        payloadOf(stuck).setWritable(false)

        try {
            assertEquals(1, repository.deleteForever(setOf(stuck.id, gone.id)).count { it.isSuccess })
            assertTrue(repository.deleteForever(setOf(stuck.id)).single().isFailure)
            assertEquals(listOf("stuck"), listedNames())
        } finally {
            payloadOf(stuck).setWritable(true)
        }

        assertEquals(1, repository.deleteForever(setOf(stuck.id)).count { it.isSuccess })
        assertEquals(emptyList<String>(), listedNames())
    }

    @Test
    fun restore_ofSeveralItems_bringsBackWhatItCanAndKeepsTheRestListed() = runTest {
        val (first, second) = listOf(file("first.txt"), file("second.txt"))
        val (one, lost, two) = trashed(first, file("lost.txt"), second)
        payloadOf(lost).delete()

        val results = repository.restore(setOf(one.id, lost.id, two.id, "unknown"))

        assertEquals(setOf(first, second), results.mapNotNull { it.getOrNull()?.file }.toSet())
        assertEquals(
            setOf("복원할 파일이 없습니다", "휴지통 항목을 찾을 수 없습니다"),
            results.mapNotNull { it.exceptionOrNull()?.message }.toSet(),
        )
        assertEquals(listOf("lost.txt"), listedNames())
    }

    @Test
    fun restore_ofTwoItemsWithTheSameNameAndFolder_keepsBoth() = runTest {
        val source = file("same.txt")
        val (first) = trashed(source)
        val (second) = trashed(source.apply { writeText("newer") })

        val restored = repository.restore(setOf(first.id, second.id)).map { it.getOrThrow().file }

        assertEquals(setOf("same.txt", "newer"), restored.map { it.readText() }.toSet())
        assertEquals(2, restored.toSet().size)
    }

    @Test
    fun restore_ofALongNameThatIsTakenAgain_shortensItAndKeepsTheExtension() = runTest {
        val source = File(tempFolder.newFolder("long"), "가".repeat(82) + "aaaaa.mp4").apply { writeText("first") }
        val (trashed) = trashed(source)
        source.writeText("second")

        val restored = repository.restore(trashed.id).getOrThrow()

        assertEquals("first", restored.readText())
        assertEquals("second", source.readText())
        assertTrue(restored.name, restored.name.startsWith("가".repeat(81)) && restored.name.endsWith("_restore.mp4"))
    }

    @Test
    fun withSizes_measuresFilesAndFoldersAndLeavesAMissingFileUnknown() = runTest {
        val (_, _, gone) = trashed(file("four"), folderWithFiles("folder"), file("gone.txt"))
        payloadOf(gone).delete()

        val sizes = repository.withSizes(repository.list()).associate { it.name to it.sizeBytes }

        assertEquals(mapOf("four" to 4L, "folder" to 600L, "gone.txt" to null), sizes)
    }
}
