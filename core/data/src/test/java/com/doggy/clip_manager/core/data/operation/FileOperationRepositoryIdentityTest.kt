package com.doggy.clip_manager.core.data.operation

import android.content.Context
import android.database.sqlite.SQLiteFullException
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import java.util.zip.ZipFile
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
class FileOperationRepositoryIdentityTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()

    private class RecordingIdentity : MediaIdentityRepository {
        val moves = mutableListOf<Pair<String, String>>()
        override suspend fun resolve(path: String): String? = null
        override suspend fun onMoved(from: String, to: String) { moves += from to to }
    }

    private class FullStorageIdentity : MediaIdentityRepository {
        var calls = 0
        override suspend fun resolve(path: String): String = fail()
        override suspend fun onMoved(from: String, to: String) { fail() }
        private fun fail(): Nothing {
            calls++
            throw SQLiteFullException("injected")
        }
    }

    private val fullStorage = FullStorageIdentity()

    private fun entryNames(archive: File): Set<String> = ZipFile(archive).use { zip -> zip.entries().asSequence().map { it.name }.toSet() }

    @Test
    fun moveIntoArchive_whenTheIdentityCannotBeStored_stillFinishesTheMove() = runTest {
        val archive = ArchiveFixtures.buildZip(tmp.newFile("pack.zip"), mapOf("a.txt" to byteArrayOf(1)))
        val source = tmp.newFile("b.txt").apply { writeText("b") }

        val outcome = FileOperationRepository(context, archives, fullStorage)
            .copyOrMove(listOf(FileOperationSource.Local(source)), OperationDestination.ArchiveDirectory(archive, ""), move = true).single()

        assertTrue("move failed: ${outcome.error}", outcome.succeeded)
        assertFalse(source.exists())
        assertEquals(setOf("a.txt", "b.txt"), entryNames(archive))
        assertEquals(1, fullStorage.calls)
    }

    @Test
    fun moveOutOfArchive_whenTheIdentityCannotBeStored_stillFinishesTheMove() = runTest {
        val archive = ArchiveFixtures.buildZip(tmp.newFile("pack.zip"), mapOf("a.txt" to byteArrayOf(1), "b.txt" to byteArrayOf(2)))
        val out = tmp.newFolder("out")

        val outcome = FileOperationRepository(context, archives, fullStorage)
            .copyOrMove(listOf(FileOperationSource.Archived(archive, "b.txt")), OperationDestination.Directory(out), move = true).single()

        assertTrue("move failed: ${outcome.error}", outcome.succeeded)
        assertEquals(listOf<Byte>(2), File(out, "b.txt").readBytes().toList())
        assertEquals(setOf("a.txt"), entryNames(archive))
        assertEquals(1, fullStorage.calls)
    }

    @Test
    fun moveAndRename_whenTheIdentityCannotBeStored_succeedAndStillReachTheObservers() = runTest {
        val seen = mutableListOf<Pair<String, String>>()
        val repository = FileOperationRepository(context, archives, fullStorage, setOf(FileMoveObserver { from, to -> seen += from to to }))
        val source = tmp.newFile("m.bin")
        val moved = File(tmp.newFolder("shelf"), "m.bin")
        val renamed = File(moved.parentFile, "n.bin")

        val outcome = repository
            .copyOrMove(listOf(FileOperationSource.Local(source)), OperationDestination.Directory(moved.parentFile!!), move = true).single()

        assertTrue("move failed: ${outcome.error}", outcome.succeeded)
        assertEquals(NameChange.Done(renamed), repository.rename(moved, "n.bin"))
        assertEquals(listOf(source.path to moved.path, moved.path to renamed.path), seen)
        assertEquals(2, fullStorage.calls)
    }

    @Test
    fun copyOrMove_moveSuccess_onMovedCalledOnceWithSourceAndDestinationPaths() = runTest {
        val identity = RecordingIdentity()
        val repository = FileOperationRepository(context, archives, identity)
        val source = tmp.newFile("m.bin").apply { writeBytes("move".toByteArray()) }
        val destDir = tmp.newFolder("dest-move")

        val outcome = repository.copyOrMove(
            sources = listOf(FileOperationSource.Local(source)),
            destination = OperationDestination.Directory(destDir),
            move = true,
        ).single()

        assertTrue(outcome.succeeded)
        val dest = File(destDir, outcome.destinationName ?: source.name)
        assertEquals(listOf(source.absolutePath to dest.absolutePath), identity.moves)
    }

    @Test
    fun copyOrMove_moveFailure_noOnMovedCall() = runTest {
        val identity = RecordingIdentity()
        val repository = object : FileOperationRepository(context, archives, identity) {
            override fun moveWithinVolume(from: File, to: File): Boolean = false
            public override suspend fun verify(source: FileOperationSource, destination: File): Boolean = false
        }
        val source = tmp.newFile("f.bin").apply { writeBytes("fail".toByteArray()) }
        val destDir = tmp.newFolder("dest-fail")

        val outcome = repository.copyOrMove(
            sources = listOf(FileOperationSource.Local(source)),
            destination = OperationDestination.Directory(destDir),
            move = true,
        ).single()

        assertFalse(outcome.succeeded)
        assertTrue(source.exists())
        assertEquals(emptyList<Pair<String, String>>(), identity.moves)
    }

    @Test
    fun copyOrMove_copy_noOnMovedCall() = runTest {
        val identity = RecordingIdentity()
        val repository = FileOperationRepository(context, archives, identity)
        val source = tmp.newFile("c.bin").apply { writeBytes("copy".toByteArray()) }
        val destDir = tmp.newFolder("dest-copy")

        val outcome = repository.copyOrMove(
            sources = listOf(FileOperationSource.Local(source)),
            destination = OperationDestination.Directory(destDir),
            move = false,
        ).single()

        assertTrue(outcome.succeeded)
        assertEquals(emptyList<Pair<String, String>>(), identity.moves)
    }
}
