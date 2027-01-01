package com.doggy.clip_manager.core.data.operation

import android.content.Context
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrashLedgerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val repository by lazy { TrashRepository(context, ArchiveRepository()) { 1_000L } }
    private val trashDir: File get() = File(Environment.getExternalStorageDirectory(), ".clip_trash")
    private val ledger: File get() = File(trashDir, "metadata.json")
    private val downloads: File get() = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

    private suspend fun trash(vararg names: String): List<TrashOutcome> =
        repository.delete(names.map { FileOperationSource.Local(tempFolder.newFile(it).apply { writeText("text of $it") }) })

    private suspend fun restoredTexts(): Set<String> =
        repository.list().map { repository.restore(it.id).getOrThrow().readText() }.toSet()

    private suspend fun <T> withUnreadableLedger(act: suspend () -> T): T {
        ledger.setReadable(false)
        return try {
            act()
        } finally {
            ledger.setReadable(true)
        }
    }

    @Test
    fun delete_whileTheLedgerCannotBeRead_failsAndKeepsTheEarlierEntries() = runTest {
        trash("earlier.txt")
        val next = tempFolder.newFile("next.txt").apply { writeText("still here") }

        val outcome = withUnreadableLedger { repository.delete(listOf(FileOperationSource.Local(next))).single() }

        assertEquals(listOf("earlier.txt"), repository.list().map { it.name })
        assertEquals(TrashOutcome.Failed(FileOperationSource.Local(next), LEDGER_UNREADABLE), outcome)
        assertEquals("still here", next.readText())
    }

    @Test
    fun list_whileTheLedgerCannotBeRead_saysSoInsteadOfShowingAnEmptyTrash() = runTest {
        trash("earlier.txt")

        withUnreadableLedger {
            try {
                fail("listed ${repository.list()}")
            } catch (e: IOException) {
                assertEquals(LEDGER_UNREADABLE, e.message)
            }
        }
    }

    @Test
    fun delete_afterTheLedgerWasCutShort_keepsItsBytesAndEveryTrashedFile() = runTest {
        trash("first.txt", "second.txt")
        val cutShort = ledger.readText().dropLast(20)
        ledger.writeText(cutShort)

        assertTrue(trash("third.txt").single() is TrashOutcome.Trashed)

        assertTrue(trashDir.listFiles().orEmpty().any { it.isFile && it.readText() == cutShort })
        assertEquals(setOf("text of first.txt", "text of second.txt", "text of third.txt"), restoredTexts())
    }

    @Test
    fun list_withOneBrokenRow_keepsTheOtherRowsAndShowsTheFileOfTheBrokenOne() = runTest {
        trashDir.mkdirs()
        File(trashDir, "good-id").writeText("good")
        File(trashDir, "broken-id").writeText("broken")
        ledger.writeText(
            """[{"id":"broken-id","name":"lost.txt"},""" +
                """{"id":"good-id","name":"good.txt","originalParent":"${tempFolder.root.path}","archiveOrigin":"","deletedAtMillis":900}]""",
        )

        val listed = repository.list()

        assertEquals(listOf("good.txt", "broken-id"), listed.map { it.name })
        assertEquals(File(downloads, "broken-id"), repository.restore("broken-id").getOrThrow())
        assertEquals("broken", File(downloads, "broken-id").readText())
        assertEquals(listOf("good.txt"), repository.list().map { it.name })
    }

    @Test
    fun empty_keepsAnItemThatWasTrashedAfterTheListWasRead() = runTest {
        trash("listed.txt")
        val listed = repository.list().map { it.id }.toSet()
        trash("later.txt")

        assertTrue(repository.empty(listed).isSuccess)

        val kept = repository.list().single()
        assertEquals("later.txt", kept.name)
        assertEquals("later.txt", repository.restore(kept.id).getOrThrow().name)
    }

    @Test
    fun empty_afterTheLedgerBroke_leavesNothingBehind() = runTest {
        trash("first.txt")
        ledger.writeText("not json")
        val listed = repository.list().map { it.id }.toSet()

        assertTrue(repository.empty(listed).isSuccess)

        assertEquals(setOf("metadata.json", "expiry-start"), trashDir.list().orEmpty().toSet())
        assertEquals(emptyList<TrashEntry>(), repository.list())
    }

    private companion object {
        const val LEDGER_UNREADABLE = "휴지통 목록을 읽지 못했습니다"
    }
}
