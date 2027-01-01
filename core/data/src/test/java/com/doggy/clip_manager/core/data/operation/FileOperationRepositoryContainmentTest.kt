package com.doggy.clip_manager.core.data.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FileOperationRepositoryContainmentTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()
    private val repository = FileOperationRepository(context, archives)
    private val intoItself = "폴더를 그 안으로 복사할 수 없습니다"
    private val overItsHolder = "고른 항목이 들어 있는 폴더나 압축 파일은 덮어쓸 수 없습니다"

    @Test
    fun moveArchivedFolderIntoItsOwnSubfolder_isRefusedAndKeepsTheFolder() = runTest {
        val archive = ArchiveFixtures.buildZip(
            tempFolder.newFile("pack.zip"),
            mapOf("album/x.txt" to payload(5, seed = 1), "album/sub/y.txt" to payload(6, seed = 2)),
        )

        val outcome = repository.copyOrMove(
            listOf(FileOperationSource.Archived(archive, "album")),
            OperationDestination.ArchiveDirectory(archive, "album/sub"),
            move = true,
        ).single()

        assertEquals(listOf("album"), archives.list(archive).entries.map { it.path })
        assertEquals(setOf("album/x.txt", "album/sub"), archives.list(archive, "album").entries.map { it.path }.toSet())
        assertArrayEquals(payload(5, seed = 1), archives.open(archive, "album/x.txt"))
        assertArrayEquals(payload(6, seed = 2), archives.open(archive, "album/sub/y.txt"))
        assertEquals(intoItself, outcome.error)
    }

    @Test
    fun moveFolderIntoAnArchiveInsideIt_isRefusedAndKeepsBoth() = runTest {
        val folder = tempFolder.newFolder("album")
        File(folder, "x.txt").writeBytes(payload(5))
        val archive = ArchiveFixtures.buildZip(File(folder, "box.zip"), mapOf("keep.txt" to payload(7)))
        val before = archive.readBytes()

        val outcome = repository.copyOrMove(
            listOf(FileOperationSource.Local(folder)),
            OperationDestination.ArchiveDirectory(archive, ""),
            move = true,
        ).single()

        assertTrue("the folder must survive", folder.isDirectory)
        assertArrayEquals(payload(5), File(folder, "x.txt").readBytes())
        assertArrayEquals(before, archive.readBytes())
        assertEquals(intoItself, outcome.error)
    }

    @Test
    fun copyFolderIntoItsOwnSubfolder_isRefusedAndWritesNothing() = runTest {
        val folder = tempFolder.newFolder("album")
        val sub = File(folder, "sub").apply { mkdir() }
        File(folder, "x.txt").writeBytes(payload(5))

        val outcome = repository.copyOrMove(listOf(FileOperationSource.Local(folder)), OperationDestination.Directory(sub)).single()

        assertEquals(intoItself, outcome.error)
        assertEquals(setOf("sub", "x.txt"), folder.list().orEmpty().toSet())
        assertEquals(emptyList<String>(), sub.list().orEmpty().toList())
    }

    private fun write(path: String, text: String): File = File(tempFolder.root, path).apply {
        parentFile?.mkdirs()
        writeText(text)
    }

    private fun texts(): Map<String, String> =
        tempFolder.root.walkTopDown().filter { it.isFile }.associate { it.relativeTo(tempFolder.root).invariantSeparatorsPath to it.readText() }

    private suspend fun replaceIn(source: FileOperationSource, destination: OperationDestination, move: Boolean) =
        repository.copyOrMove(listOf(source), destination, ConflictPolicy.REPLACE, move).single()

    @Test
    fun replacingAFolderWithAFolderInsideIt_isRefusedAndKeepsEveryFile() = runTest {
        write("trip/trip/trip/photo.jpg", "the only copy")
        write("trip/trip/list.txt", "list")
        val before = texts()
        val inner = FileOperationSource.Local(File(tempFolder.root, "trip/trip"))

        val outcomes = listOf(true, false).map { replaceIn(inner, OperationDestination.Directory(tempFolder.root), move = it) }

        assertEquals(before, texts())
        assertEquals(listOf(overItsHolder, overItsHolder), outcomes.map { it.error })
    }

    @Test
    fun replacingAFolderWithAFolderInsideItThatDiffersInCase_keepsEveryFile() = runTest {
        write("Trip/trip/trip/photo.jpg", "the only copy")
        write("Trip/trip/list.txt", "list")

        replaceIn(FileOperationSource.Local(File(tempFolder.root, "Trip/trip")), OperationDestination.Directory(tempFolder.root), move = true)

        assertEquals(setOf("the only copy", "list"), texts().values.toSet())
    }

    @Test
    fun replacingAnArchivedFolderWithAFolderInsideIt_isRefusedAndKeepsTheArchive() = runTest {
        val archive = ArchiveFixtures.buildZip(
            tempFolder.newFile("pack.zip"),
            mapOf("trip/trip/trip/photo.jpg" to payload(5), "trip/trip/list.txt" to payload(6)),
        )
        val before = archive.readBytes()

        val outcome = replaceIn(FileOperationSource.Archived(archive, "trip/trip"), OperationDestination.ArchiveDirectory(archive, ""), move = true)

        assertArrayEquals(before, archive.readBytes())
        assertEquals(overItsHolder, outcome.error)
    }

    @Test
    fun replacingAnArchiveWithAnEntryInsideIt_isRefusedAndKeepsTheArchive() = runTest {
        val inner = ArchiveFixtures.buildZip(tempFolder.newFile("inner.zip"), mapOf("pack.zip" to payload(5)))
        val archive = ArchiveFixtures.buildZip(tempFolder.newFile("pack.zip"), mapOf("pack.zip" to inner.readBytes(), "other.txt" to payload(6)))
        val before = archive.readBytes()

        val outcome = replaceIn(FileOperationSource.Archived(archive, "pack.zip"), OperationDestination.Directory(tempFolder.root), move = true)

        assertArrayEquals(before, archive.readBytes())
        assertEquals(overItsHolder, outcome.error)
    }
}
