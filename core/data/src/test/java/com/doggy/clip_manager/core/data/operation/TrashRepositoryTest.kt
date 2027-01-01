package com.doggy.clip_manager.core.data.operation

import android.content.Context
import android.os.Environment
import android.provider.DocumentsContract
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SEVEN_DAYS_MS = 604_800_000L
private const val DAY_MS = 86_400_000L
private val LEDGER_FILES = setOf("metadata.json", "expiry-start")

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrashRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()

    private var currentTime = 0L
    private val clock: () -> Long = { currentTime }

    private fun newRepository() = TrashRepository(context, archives, clock = clock)

    @Test
    fun expire_boundaryAges_retainsUnderSevenDaysAndExpiresAtAndOverSevenDays() = runTest {
        val repository = newRepository()
        val base = 10_000_000_000L

        currentTime = base - 1
        val overFile = tempFolder.newFile("over.bin").apply { writeBytes("over".toByteArray()) }
        repository.delete(listOf(FileOperationSource.Local(overFile)))

        currentTime = base
        val exactFile = tempFolder.newFile("exact.bin").apply { writeBytes("exact".toByteArray()) }
        repository.delete(listOf(FileOperationSource.Local(exactFile)))

        currentTime = base + 1
        val underFile = tempFolder.newFile("under.bin").apply { writeBytes("under".toByteArray()) }
        repository.delete(listOf(FileOperationSource.Local(underFile)))
        val underId = repository.list().single { it.name == "under.bin" }.id

        assertEquals(3, repository.list().size)

        currentTime = base + SEVEN_DAYS_MS
        val expiredCount = repository.expire()

        assertEquals(2, expiredCount)
        val remaining = repository.list()
        assertEquals(listOf("under.bin"), remaining.map { it.name })
        assertEquals(underId, remaining.single().id)
    }

    private val internalTrash: File get() = File(Environment.getExternalStorageDirectory(), ".clip_trash")

    private fun payloadsInTrash(): List<File> = internalTrash.listFiles().orEmpty().filter { it.name !in LEDGER_FILES }

    @Test
    fun list_aWeekAfterADelete_noLongerShowsTheEntryAndFreesItsSpace() = runTest {
        val repository = newRepository()
        currentTime = 1_000L
        repository.delete(listOf(FileOperationSource.Local(File(tempFolder.newFolder("week"), "old.txt").apply { writeText("old") })))

        currentTime = 1_000L + SEVEN_DAYS_MS

        assertEquals(emptyList<TrashEntry>(), repository.list())
        assertEquals(emptyList<File>(), payloadsInTrash())
    }

    @Test
    fun list_afterAnUpgrade_keepsAMonthOldEntryForAWeekBeforeExpiringIt() = runTest {
        val payload = File(internalTrash.apply { mkdirs() }, "month-old-id").apply { writeText("kept") }
        File(internalTrash, "metadata.json").writeText(
            """[{"id":"month-old-id","name":"old.txt","originalParent":"","archiveOrigin":"","deletedAtMillis":0}]""",
        )
        val firstExpiryRun = 30 * DAY_MS

        currentTime = firstExpiryRun
        assertEquals(listOf("old.txt"), newRepository().list().map { it.name })

        currentTime = firstExpiryRun + SEVEN_DAYS_MS - 1
        assertEquals(listOf("old.txt"), newRepository().list().map { it.name })
        assertTrue(payload.exists())

        currentTime = firstExpiryRun + SEVEN_DAYS_MS
        assertEquals(emptyList<TrashEntry>(), newRepository().list())
        assertFalse(payload.exists())
    }

    @Test
    fun delete_aWeekAfterAnEarlierDelete_clearsTheExpiredEntryFirst() = runTest {
        val repository = newRepository()
        currentTime = 1_000L
        repository.delete(listOf(FileOperationSource.Local(File(tempFolder.newFolder("first"), "old.txt").apply { writeText("old") })))

        currentTime = 1_000L + SEVEN_DAYS_MS
        repository.delete(listOf(FileOperationSource.Local(File(tempFolder.newFolder("second"), "new.txt").apply { writeText("new") })))

        assertEquals(listOf("new"), payloadsInTrash().map { it.readText() })
    }

    @Test
    fun restore_regularEntry_restoresToOriginalParentAndRemovesFromTrash() = runTest {
        val repository = newRepository()
        val originalDir = tempFolder.newFolder("original-parent")
        val bytes = "regular-restore".toByteArray()
        val source = File(originalDir, "regular.bin").apply { writeBytes(bytes) }

        repository.delete(listOf(FileOperationSource.Local(source)))
        assertFalse(source.exists())
        val entry = repository.list().single { it.name == "regular.bin" }

        val result = repository.restore(entry.id)

        assertTrue("restore failed: ${result.exceptionOrNull()}", result.isSuccess)
        val restored = result.getOrThrow()
        assertEquals(originalDir.absolutePath, restored.parentFile?.absolutePath)
        assertArrayEquals(bytes, restored.readBytes())
        assertTrue(repository.list().none { it.id == entry.id })
    }

    @Test
    fun restore_archiveOriginEntry_restoresIntoArchiveParentAsOrdinaryFile() = runTest {
        val repository = newRepository()
        val archiveDir = tempFolder.newFolder("archive-parent")
        val entryBytes = "archived-content".toByteArray()
        val archive = ArchiveFixtures.buildZip(File(archiveDir, "source.zip"), mapOf("inside.txt" to entryBytes))

        val outcomes = repository.delete(listOf(FileOperationSource.Archived(archive, "inside.txt")))
        assertTrue(outcomes.single() is TrashOutcome.Trashed)
        val entry = repository.list().single()
        assertTrue("archive-origin entries must record their archive", entry.archiveOrigin != null)

        val result = repository.restore(entry.id)

        assertTrue("restore failed: ${result.exceptionOrNull()}", result.isSuccess)
        val restored = result.getOrThrow()
        assertEquals(archiveDir.absolutePath, restored.parentFile?.absolutePath)
        assertArrayEquals(entryBytes, restored.readBytes())
    }

    @Test
    fun delete_anArchiveEntryNamedLikeTheLedger_keepsEveryEarlierEntryListedAndRestorable() = runTest {
        val repository = newRepository()
        val note = File(tempFolder.newFolder("notes"), "note.txt").apply { writeText("local bytes") }
        repository.delete(listOf(FileOperationSource.Local(note)))
        val archive = ArchiveFixtures.buildZip(
            File(tempFolder.newFolder("zips"), "bundle.zip"),
            mapOf("metadata.json" to "{\"not\":\"a ledger\"}".toByteArray()),
        )

        val outcome = repository.delete(listOf(FileOperationSource.Archived(archive, "metadata.json"))).single()

        assertTrue("archive entry was not trashed: $outcome", outcome is TrashOutcome.Trashed)
        val listed = repository.list()
        assertEquals(setOf("note.txt", "metadata.json"), listed.map { it.name }.toSet())
        assertEquals("local bytes", repository.restore(listed.single { it.name == "note.txt" }.id).getOrThrow().readText())
        assertEquals("{\"not\":\"a ledger\"}", repository.restore(listed.single { it.name == "metadata.json" }.id).getOrThrow().readText())
    }

    private val downloads: File get() = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

    @Test
    fun delete_ofAFileAnotherAppSharedReadOnly_failsSayingWhy_andLeavesNothingInTheTrash() = runTest {
        TestMediaContentProvider.reset()
        Robolectric.buildContentProvider(TestMediaContentProvider::class.java).create(TestMediaContentProvider.AUTHORITY)
        val uri = TestMediaContentProvider.registerReadOnly("attachment", "invoice.pdf", "pdf-bytes".toByteArray())
        val repository = newRepository()

        val outcome = repository.delete(listOf(FileOperationSource.Content(uri.toString(), "invoice.pdf"))).single()

        assertEquals("이 파일을 보낸 앱이 삭제를 허용하지 않습니다", (outcome as TrashOutcome.Failed).error)
        assertTrue(TestMediaContentProvider.stillPresent("attachment"))
        assertTrue(repository.list().isEmpty())
        TestMediaContentProvider.reset()
    }

    @Test
    fun delete_ofADocumentWhoseOwnerForbidsIt_failsBeforeTheFileIsRead() = runTest {
        TestMediaContentProvider.reset()
        Robolectric.buildContentProvider(TestMediaContentProvider::class.java).create(TestMediaContentProvider.AUTHORITY)
        val uri = TestMediaContentProvider.registerDocument("remote", "movie.mkv", "movie-bytes".toByteArray(), flags = 0)
        val repository = newRepository()

        val outcome = repository.delete(listOf(FileOperationSource.Content(uri.toString(), "movie.mkv"))).single()

        assertEquals("이 파일을 보낸 앱이 삭제를 허용하지 않습니다", (outcome as TrashOutcome.Failed).error)
        assertEquals(0, TestMediaContentProvider.timesOpened)
        assertTrue(repository.list().isEmpty())
        TestMediaContentProvider.reset()
    }

    @Test
    fun delete_ofADocumentWhoseOwnerAllowsIt_putsItInTheTrash() = runTest {
        TestMediaContentProvider.reset()
        Robolectric.buildContentProvider(TestMediaContentProvider::class.java).create(TestMediaContentProvider.AUTHORITY)
        val uri = TestMediaContentProvider.registerDocument(
            "own",
            "movie.mkv",
            "movie-bytes".toByteArray(),
            flags = DocumentsContract.Document.FLAG_SUPPORTS_DELETE or DocumentsContract.Document.FLAG_SUPPORTS_WRITE,
        )

        val outcome = newRepository().delete(listOf(FileOperationSource.Content(uri.toString(), "movie.mkv"))).single()

        assertTrue("$outcome", outcome is TrashOutcome.Trashed)
        TestMediaContentProvider.reset()
    }

    @Test
    fun restore_ofATrashedContentFile_putsItBackInDownload() = runTest {
        TestMediaContentProvider.reset()
        Robolectric.buildContentProvider(TestMediaContentProvider::class.java).create(TestMediaContentProvider.AUTHORITY)
        val bytes = "photo-bytes".toByteArray()
        val uri = TestMediaContentProvider.register("photo", "IMG_0009.jpg", bytes)
        val repository = newRepository()

        val trashed = repository.delete(listOf(FileOperationSource.Content(uri.toString(), "IMG_0009.jpg"))).single()
        val restored = repository.restore((trashed as TrashOutcome.Trashed).entry.id)

        assertEquals(File(downloads, "IMG_0009.jpg"), restored.getOrThrow())
        assertArrayEquals(bytes, File(downloads, "IMG_0009.jpg").readBytes())
        TestMediaContentProvider.reset()
    }

    @Test
    fun restore_ofAnEntryALedgerKeptWithoutItsFolder_putsItInDownload() = runTest {
        val trashDir = File(Environment.getExternalStorageDirectory(), ".clip_trash").apply { mkdirs() }
        File(trashDir, "legacy-id_IMG_0010.jpg").writeText("legacy")
        File(trashDir, "metadata.json").writeText(
            """[{"id":"legacy-id","name":"IMG_0010.jpg","originalParent":"","archiveOrigin":"","deletedAtMillis":0}]""",
        )

        val restored = newRepository().restore("legacy-id")

        assertEquals(File(downloads, "IMG_0010.jpg"), restored.getOrThrow())
        assertEquals("legacy", File(downloads, "IMG_0010.jpg").readText())
    }

    @Test
    fun delete_aFileWhoseNameIsNearTheNameLimit_isTrashedAndRestoredUnderItsName() = runTest {
        val repository = newRepository()
        val source = File(tempFolder.newFolder("long-name"), "a".repeat(226) + ".mp4").apply { writeText("long") }

        val outcome = repository.delete(listOf(FileOperationSource.Local(source))).single()

        assertTrue("long name was not trashed: $outcome", outcome is TrashOutcome.Trashed)
        assertFalse(source.exists())
        val restored = repository.restore((outcome as TrashOutcome.Trashed).entry.id).getOrThrow()
        assertEquals(source, restored)
        assertEquals("long", restored.readText())
    }

    @Test
    fun expire_anEntryTrashedUnderTheOldPayloadName_removesItsFile() = runTest {
        val trashDir = File(Environment.getExternalStorageDirectory(), ".clip_trash").apply { mkdirs() }
        val payload = File(trashDir, "legacy-id_old.txt").apply { writeText("old") }
        File(trashDir, "metadata.json").writeText(
            """[{"id":"legacy-id","name":"old.txt","originalParent":"","archiveOrigin":"","deletedAtMillis":0}]""",
        )
        val repository = newRepository()
        assertEquals(0, repository.expire())
        currentTime = SEVEN_DAYS_MS

        assertEquals(1, repository.expire())

        assertFalse(payload.exists())
    }

    @Test
    fun restore_nameCollisionAtDestination_usesRestoreSuffix() = runTest {
        val repository = newRepository()
        val originalDir = tempFolder.newFolder("collision-parent")
        val bytes = "collide-me".toByteArray()
        val source = File(originalDir, "collide.bin").apply { writeBytes(bytes) }
        repository.delete(listOf(FileOperationSource.Local(source)))
        val entry = repository.list().single()

        File(originalDir, "collide.bin").writeBytes("someone-else-wrote-here".toByteArray())

        val result = repository.restore(entry.id)

        assertTrue("restore failed: ${result.exceptionOrNull()}", result.isSuccess)
        val restored = result.getOrThrow()
        assertTrue(
            "restored file name must carry a _restore suffix on collision, was ${restored.name}",
            restored.name.contains("_restore"),
        )
        assertArrayEquals(bytes, restored.readBytes())
        assertEquals("someone-else-wrote-here".toByteArray().toList(), File(originalDir, "collide.bin").readBytes().toList())
    }

    @Test
    fun restore_unavailableDestination_keepsTrashEntryAndReportsFailure() = runTest {
        val repository = newRepository()
        val originalDir = tempFolder.newFolder("vanishing-parent")
        val bytes = "orphaned".toByteArray()
        val source = File(originalDir, "orphan.bin").apply { writeBytes(bytes) }
        repository.delete(listOf(FileOperationSource.Local(source)))
        val entry = repository.list().single()

        originalDir.deleteRecursively()
        originalDir.writeBytes(ByteArray(0))

        val result = repository.restore(entry.id)

        assertTrue(result.isFailure)
        val remaining = repository.list().singleOrNull { it.id == entry.id }
        assertTrue("trash entry and metadata must be kept when restore destination is unavailable", remaining != null)
        assertEquals(entry, remaining)
    }

    @Test
    fun delete_twoDeletesAtOnce_keepBothInTheTrash() = runTest {
        val bothStamped = CountDownLatch(2)
        val repository = TrashRepository(context, archives) {
            bothStamped.countDown()
            bothStamped.await(1, TimeUnit.SECONDS)
            0L
        }
        val files = listOf(tempFolder.newFile("a.bin"), tempFolder.newFile("b.bin"))

        files.map { async { repository.delete(listOf(FileOperationSource.Local(it))) } }.awaitAll()

        assertEquals(setOf("a.bin", "b.bin"), repository.list().map { it.name }.toSet())
    }

    @Test
    fun restore_duringADelete_keepsTheDeletedFileAndDropsTheRestoredOne() = runTest {
        var stamp: () -> Long = { 0L }
        val repository = TrashRepository(context, archives) { stamp() }
        val restoring = tempFolder.newFile("restored.bin")
        repository.delete(listOf(FileOperationSource.Local(restoring)))
        val id = repository.list().single().id
        val stamping = CompletableDeferred<Unit>()
        val restored = CountDownLatch(1)
        stamp = {
            stamping.complete(Unit)
            restored.await(1, TimeUnit.SECONDS)
            0L
        }

        val deleting = async { repository.delete(listOf(FileOperationSource.Local(tempFolder.newFile("deleted.bin")))) }
        stamping.await()
        val result = repository.restore(id).also { restored.countDown() }
        deleting.await()

        assertTrue("restore failed: ${result.exceptionOrNull()}", result.isSuccess)
        assertTrue(restoring.exists())
        assertEquals(listOf("deleted.bin"), repository.list().map { it.name })
    }
}
