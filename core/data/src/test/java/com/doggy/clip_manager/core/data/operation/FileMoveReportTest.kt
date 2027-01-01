package com.doggy.clip_manager.core.data.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.metadata.identityRepository
import com.doggy.clip_manager.core.data.metadata.newInMemoryDatabase
import com.doggy.clip_manager.core.data.metadata.recentRepository
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.RecentPlayback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FileMoveReportTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private class Moves : FileMoveObserver, MediaIdentityRepository {
        val seen = mutableListOf<Pair<String, String>>()

        override suspend fun resolve(path: String): String? = null

        override suspend fun onMoved(from: String, to: String) {
            seen += from to to
        }
    }

    private val identities = Moves()
    private val observer = Moves()

    private fun repository(vararg observers: FileMoveObserver, withinVolume: Boolean = true) =
        object : FileOperationRepository(context, ArchiveRepository(), identities, observers.toSet()) {
            override fun moveWithinVolume(from: File, to: File): Boolean = withinVolume && super.moveWithinVolume(from, to)
        }

    private suspend fun FileOperationRepository.transfer(source: File, directory: File, move: Boolean) = copyOrMove(
        sources = listOf(FileOperationSource.Local(source)),
        destination = OperationDestination.Directory(directory),
        move = move,
    ).single()

    private fun assertReported(vararg moves: Pair<File, File>) {
        val expected = moves.map { (from, to) -> from.path to to.path }
        assertEquals("identities", expected, identities.seen)
        assertEquals("observer", expected, observer.seen)
    }

    private fun folderWithFiles(name: String): File = tmp.newFolder(name).also { folder ->
        File(folder, "a.cbz").writeText("a")
        File(folder, "deep").mkdir()
        File(folder, "deep/b.cbz").writeText("b")
    }

    @Test
    fun renamedFile_isReportedWithItsOldAndNewPath() = runTest {
        val before = tmp.newFile("before.cbz")

        repository(observer).rename(before, "after.cbz")

        assertReported(before to File(tmp.root, "after.cbz"))
    }

    @Test
    fun fileMovedToAnotherFolder_isReported() = runTest {
        val source = tmp.newFile("book.cbz")
        val shelf = tmp.newFolder("shelf")

        assertTrue(repository(observer).transfer(source, shelf, move = true).succeeded)

        assertReported(source to File(shelf, "book.cbz"))
    }

    @Test
    fun fileMovedToAnotherVolume_isReported() = runTest {
        val source = tmp.newFile("book.cbz").apply { writeText("pages") }
        val card = tmp.newFolder("card")

        assertTrue(repository(observer, withinVolume = false).transfer(source, card, move = true).succeeded)

        assertReported(source to File(card, "book.cbz"))
    }

    @Test
    fun renamedFolder_isReportedOnceWithItsOwnPath() = runTest {
        val folder = folderWithFiles("before")

        repository(observer).rename(folder, "after")

        assertReported(folder to File(tmp.root, "after"))
    }

    @Test
    fun folderMovedToAnotherFolderOrVolume_isReportedOnceWithItsOwnPath() = runTest {
        val near = folderWithFiles("near")
        val far = folderWithFiles("far")
        val target = tmp.newFolder("target")

        assertTrue(repository(observer).transfer(near, target, move = true).succeeded)
        assertTrue(repository(observer, withinVolume = false).transfer(far, target, move = true).succeeded)

        assertReported(near to File(target, "near"), far to File(target, "far"))
    }

    @Test
    fun copies_areNotReported() = runTest {
        val target = tmp.newFolder("target")

        assertTrue(repository(observer).transfer(tmp.newFile("book.cbz"), target, move = false).succeeded)
        assertTrue(repository(observer).transfer(folderWithFiles("folder"), target, move = false).succeeded)

        assertReported()
    }

    @Test
    fun renameThatFails_isNotReported() = runTest {
        val source = tmp.newFile("a.cbz")
        tmp.newFile("taken.cbz")

        assertEquals(NameChange.AlreadyExists, repository(observer).rename(source, "taken.cbz"))

        assertReported()
    }

    @Test
    fun observerThatThrows_neitherFailsTheMoveNorStopsTheOtherObservers() = runTest {
        val failing = FileMoveObserver { _, _ -> error("injected") }
        val last = Moves()
        val source = tmp.newFile("book.cbz")
        val shelf = tmp.newFolder("shelf")

        val outcome = repository(failing, last, observer).transfer(source, shelf, move = true)

        assertTrue(outcome.succeeded)
        assertTrue(File(shelf, "book.cbz").exists())
        assertReported(source to File(shelf, "book.cbz"))
        assertEquals(observer.seen, last.seen)
        assertEquals(NameChange.Done(File(shelf, "new.cbz")), repository(failing, observer).rename(File(shelf, "book.cbz"), "new.cbz"))
    }

    @Test
    fun observerThatIsCancelled_cancelsTheOperation() = runTest {
        val cancelled = FileMoveObserver { _, _ -> throw CancellationException("stop") }
        val source = tmp.newFile("book.cbz")

        try {
            repository(cancelled).transfer(source, tmp.newFolder("shelf"), move = true)
        } catch (e: CancellationException) {
            assertEquals("stop", e.message)
            return@runTest
        }
        fail("the cancellation must reach the caller")
    }

    @Test
    fun withoutObservers_movesAndRenamesStillReachTheIdentities() = runTest {
        val source = tmp.newFile("book.cbz")

        assertEquals(NameChange.Done(File(tmp.root, "new.cbz")), repository().rename(source, "new.cbz"))

        assertEquals(listOf(source.path to File(tmp.root, "new.cbz").path), identities.seen)
    }

    @Test
    fun renamedFolder_keepsWhatIsStoredForTheFilesBelowIt() = runTest {
        val db = newInMemoryDatabase()
        try {
            val identity = db.identityRepository()
            val recents = db.recentRepository()
            val folder = folderWithFiles("before")
            val known = File(folder, "deep/b.cbz")
            val fingerprint = checkNotNull(identity.resolve(known.path))
            recents.record(RecentPlayback(File(folder, "a.cbz").path, 7_000, playedAtMs = 1))

            FileOperationRepository(context, ArchiveRepository(), identity).rename(folder, "after")

            val after = File(tmp.root, "after")
            assertFalse(folder.exists())
            assertEquals(listOf(File(after, "deep/b.cbz").path), db.fileIdentityDao().getByPaths(listOf(File(after, "deep/b.cbz").path)).map { it.path })
            assertEquals(fingerprint, identity.resolve(File(after, "deep/b.cbz").path))
            assertEquals(7_000L, recents.latest(File(after, "a.cbz").path, null)?.lastPositionMs)
        } finally {
            db.close()
        }
    }

    @Test
    fun folderThatLeavesAFileBehind_isReportedFileByFile() = runTest {
        val folder = folderWithFiles("camera")
        val card = tmp.newFolder("card")
        val meter = TransferMeter { if (it.filesDone == 2) File(folder, "late.cbz").writeText("late") }

        repository(observer, withinVolume = false)
            .copyOrMove(listOf(FileOperationSource.Local(folder)), OperationDestination.Directory(card), move = true, meter = meter)

        val moved = listOf("a.cbz", "deep/b.cbz").map { File(folder, it).path to File(card, "camera/$it").path }.toSet()
        assertEquals("identities", moved, identities.seen.toSet())
        assertEquals("observer", moved, observer.seen.toSet())
    }

    @Test
    fun fileThatIsCopiedButCannotBeDeleted_isNotReported() = runTest {
        val locked = tmp.newFolder("locked")
        val source = File(locked, "book.cbz").apply { writeText("pages") }
        locked.setWritable(false)

        repository(observer, withinVolume = false).transfer(source, tmp.newFolder("card"), move = true)
        locked.setWritable(true)

        assertReported()
    }
}
