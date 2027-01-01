package com.doggy.clip_manager.core.data.operation

import android.content.Context
import android.os.Environment
import android.os.Process
import android.os.storage.StorageManager
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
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
class TrashRepositoryVolumeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val repository by lazy { TrashRepository(context, ArchiveRepository()) { 0L } }
    private lateinit var card: File

    @Before
    fun mountCard() {
        card = tempFolder.newFolder("1A2B-3C4D")
        val volume = StorageVolumeBuilder("public:179,1", card, "SD 카드", Process.myUserHandle(), Environment.MEDIA_MOUNTED)
            .setIsPrimary(false)
            .setIsRemovable(true)
            .build()
        shadowOf(context.getSystemService(StorageManager::class.java)).addStorageVolume(volume)
    }

    private fun payloadsIn(root: File): List<String> =
        File(root, ".clip_trash").listFiles().orEmpty().map { it.name }.filter { it !in setOf("metadata.json", "expiry-start") }

    @Test
    fun delete_aFileOnTheCardStaysOnTheCardAndUndoPutsItBack() = runTest {
        val dir = File(card, "DCIM").apply { mkdirs() }
        val clip = File(dir, "clip.mp4").apply { writeText("card bytes") }

        val outcome = repository.delete(listOf(FileOperationSource.Local(clip))).single() as TrashOutcome.Trashed

        assertFalse(clip.exists())
        assertEquals(1, payloadsIn(card).size)
        assertEquals(emptyList<String>(), payloadsIn(Environment.getExternalStorageDirectory()))
        assertEquals(listOf("clip.mp4"), repository.list().map { it.name })

        val restored = repository.restore(outcome.entry.id).getOrThrow()

        assertEquals(clip, restored)
        assertEquals("card bytes", restored.readText())
        assertEquals(emptyList<String>(), payloadsIn(card))
        assertTrue(repository.list().isEmpty())
    }

    @Test
    fun delete_internalAndCardFilesEachGoToTheirOwnVolumesTrash() = runTest {
        val internal = File(Environment.getExternalStorageDirectory(), "note.txt").apply {
            parentFile?.mkdirs()
            writeText("internal")
        }
        val onCard = File(card, "song.mp3").apply { writeText("card") }

        repository.delete(listOf(FileOperationSource.Local(internal), FileOperationSource.Local(onCard)))

        assertEquals(1, payloadsIn(Environment.getExternalStorageDirectory()).size)
        assertEquals(1, payloadsIn(card).size)
        assertEquals("card", File(File(card, ".clip_trash"), payloadsIn(card).single()).readText())
        assertEquals(setOf("note.txt", "song.mp3"), repository.list().map { it.name }.toSet())

        assertTrue(repository.empty(repository.list().map { it.id }.toSet()).isSuccess)

        assertTrue(repository.list().isEmpty())
        assertEquals(emptyList<String>(), payloadsIn(card))
    }

    private suspend fun trashedOnBothVolumes(): String {
        val internal = Environment.getExternalStorageDirectory()
        val note = File(internal, "note.txt").apply {
            parentFile?.mkdirs()
            writeText("internal")
        }
        val outcome = repository.delete(listOf(FileOperationSource.Local(note))).single() as TrashOutcome.Trashed
        File(internal, ".clip_trash").copyRecursively(File(card, ".clip_trash"))
        return outcome.entry.id
    }

    @Test
    fun aTrashCopiedToTheCard_listsItsItemOnce_andDeleteForeverTakesOneCopy() = runTest {
        val id = trashedOnBothVolumes()
        assertEquals(listOf(id), repository.list().map { it.id })

        assertEquals(1, repository.deleteForever(setOf(id)).count { it.isSuccess })

        assertEquals(emptyList<String>(), payloadsIn(Environment.getExternalStorageDirectory()))
        assertEquals(listOf(id), payloadsIn(card))
        assertEquals(listOf(id), repository.list().map { it.id })
    }

    @Test
    fun aTrashCopiedToTheCard_restoresTheInternalCopyFirst_andTheOtherOneOnTheCard() = runTest {
        val id = trashedOnBothVolumes()

        assertEquals(1, repository.restore(setOf(id)).size)
        assertEquals("internal", File(Environment.getExternalStorageDirectory(), "note.txt").readText())
        assertEquals(listOf(id), payloadsIn(card))

        assertEquals(File(card, "Download/note.txt"), repository.restore(id).getOrThrow())
        assertTrue(repository.list().isEmpty())
    }

    @Test
    fun deleteForever_ofItemsOnBothVolumes_removesTheChosenOnesOnly() = runTest {
        val internal = File(Environment.getExternalStorageDirectory(), "note.txt").apply {
            parentFile?.mkdirs()
            writeText("internal")
        }
        val (gone, kept) = listOf("gone.mp3", "kept.mp3").map { File(card, it).apply { writeText(it) } }
        repository.delete(listOf(internal, gone, kept).map { FileOperationSource.Local(it) })
        val chosen = repository.list().filter { it.name != "kept.mp3" }.map { it.id }.toSet()

        assertEquals(2, repository.deleteForever(chosen).count { it.isSuccess })

        assertEquals(listOf("kept.mp3"), repository.list().map { it.name })
        assertEquals(emptyList<String>(), payloadsIn(Environment.getExternalStorageDirectory()))
        assertEquals(repository.list().map { it.id }, payloadsIn(card))
    }

    @Test
    fun delete_aCardThatCannotHoldATrashFailsItsFileAndStillTrashesTheRest() = runTest {
        File(card, ".clip_trash").writeText("a file where the trash folder belongs")
        val onCard = File(card, "clip.mp4").apply { writeText("card bytes") }
        val internal = File(Environment.getExternalStorageDirectory(), "note.txt").apply {
            parentFile?.mkdirs()
            writeText("internal")
        }

        val outcomes = repository.delete(listOf(FileOperationSource.Local(onCard), FileOperationSource.Local(internal)))

        assertTrue(outcomes[0] is TrashOutcome.Failed)
        assertTrue(outcomes[1] is TrashOutcome.Trashed)
        assertEquals("card bytes", onCard.readText())
        assertEquals(listOf("note.txt"), repository.list().map { it.name })
    }

    @Test
    fun delete_aTrashWhoseLedgerCannotBeWrittenLeavesTheFileWhereItWas() = runTest {
        File(card, ".clip_trash/metadata.json/occupied").apply {
            parentFile?.mkdirs()
            writeText("")
        }
        val clip = File(card, "clip.mp4").apply { writeText("card bytes") }

        val outcome = repository.delete(listOf(FileOperationSource.Local(clip))).single()

        assertTrue(outcome is TrashOutcome.Failed)
        assertEquals("card bytes", clip.readText())
        assertEquals(emptyList<String>(), payloadsIn(card))
    }

    @Test
    fun delete_toATrashOnAReadOnlyCard_saysSoInAPlainSentence() = runTest {
        val trash = File(card, ".clip_trash").apply { mkdirs() }
        val clip = File(card, "clip.mp4").apply { writeText("card bytes") }
        trash.setWritable(false)

        val outcome = try {
            repository.delete(listOf(FileOperationSource.Local(clip))).single()
        } finally {
            trash.setWritable(true)
        }

        assertEquals(TrashOutcome.Failed(FileOperationSource.Local(clip), TRASH_UNWRITABLE), outcome)
        assertEquals("card bytes", clip.readText())
    }

    @Test
    fun list_ofAnExpiredEntryOnAReadOnlyCard_stillListsIt() = runTest {
        val trash = File(card, ".clip_trash").apply { mkdirs() }
        File(trash, "old-id").writeText("old")
        File(trash, "metadata.json").writeText(
            """[{"id":"old-id","name":"old.txt","originalParent":"${card.absolutePath}","archiveOrigin":"","deletedAtMillis":0}]""",
        )
        trash.setWritable(false)
        val aWeekLater = TrashRepository(context, ArchiveRepository()) { 604_800_000L }

        val listed = try {
            aWeekLater.list()
        } finally {
            trash.setWritable(true)
        }

        assertEquals(listOf("old.txt"), listed.map { it.name })
    }

    @Test
    fun delete_aFileThatIsAlreadyGone_isNotBlamedOnTheTrash() = runTest {
        val gone = File(card, "gone.mp4")

        val outcome = repository.delete(listOf(FileOperationSource.Local(gone))).single() as TrashOutcome.Failed

        assertNotEquals(TRASH_UNWRITABLE, outcome.error)
        assertTrue(repository.list().isEmpty())
    }

    private companion object {
        const val TRASH_UNWRITABLE = "휴지통으로 옮길 수 없습니다. 저장소가 읽기 전용이거나 가득 찼습니다."
    }
}
