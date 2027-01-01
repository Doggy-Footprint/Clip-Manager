package com.doggy.clip_manager.core.data.operation

import android.content.Context
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class ArchiveEntryNamesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()
    private val files by lazy { FileOperationRepository(context, archives) }

    private val dotTar = mapOf(
        "./" to ByteArray(0),
        "./a.txt" to payload(5, seed = 1),
        "./sub/" to ByteArray(0),
        "./sub/b.txt" to payload(7, seed = 2),
    )

    @Before
    fun setUp() {
        TestMediaContentProvider.reset()
        Robolectric.buildContentProvider(TestMediaContentProvider::class.java).create(TestMediaContentProvider.AUTHORITY)
    }

    @After
    fun tearDown() {
        TestMediaContentProvider.reset()
    }

    private fun refusedBySharedStorage(name: String): Boolean = name.any { it < ' ' || it == '\u007f' || it in "\"*:<>?\\|" }

    private fun namesUnder(dir: File): List<String> = dir.walkTopDown().drop(1).map { it.name }.toList()

    @Test
    fun list_tarPackedFromDot_showsItsEntriesAtTheTop() = runTest {
        val archive = ArchiveFixtures.buildTarGz(tempFolder.newFile("dot.tar.gz"), dotTar)

        assertEquals(listOf(ArchiveEntry("a.txt", false, 5), ArchiveEntry("sub", true, 0)), archives.list(archive).entries)
        assertEquals(listOf(ArchiveEntry("sub/b.txt", false, 7)), archives.list(archive, "sub").entries)
        assertArrayEquals(payload(5, seed = 1), archives.open(archive, "a.txt"))
    }

    @Test
    fun extract_tarPackedFromDot_unpacksItsEntriesWithoutADotFolder() = runTest {
        val dir = tempFolder.newFolder("dot")
        val archive = ArchiveFixtures.buildTarGz(File(dir, "dot.tar.gz"), dotTar)

        val folder = files.extract(archive, password = null).getOrThrow().folder

        assertEquals(setOf("a.txt", "sub"), folder.list().orEmpty().toSet())
        assertArrayEquals(payload(7, seed = 2), File(folder, "sub/b.txt").readBytes())
    }

    @Test
    fun extract_tarPackedFromDotAfterAnEditInsideIt_unpacksTheEditedEntries() = runTest {
        val dir = tempFolder.newFolder("dot-edit")
        val archive = ArchiveFixtures.buildTarGz(File(dir, "dot.tar.gz"), dotTar)

        archives.edit(archive, listOf(ArchiveEdit.Rename("a.txt", "c.txt"))).getOrThrow()
        val folder = files.extract(archive, password = null).getOrThrow().folder

        assertEquals(setOf("c.txt", "sub"), folder.list().orEmpty().toSet())
        assertArrayEquals(payload(5, seed = 1), File(folder, "c.txt").readBytes())
        assertArrayEquals(payload(7, seed = 2), File(folder, "sub/b.txt").readBytes())
    }

    @Test
    fun copyOrMove_aFolderOfATarPackedFromDot_copiesItsFiles() = runTest {
        val archive = ArchiveFixtures.buildTarGz(tempFolder.newFile("dot-copy.tar.gz"), dotTar)
        val destination = tempFolder.newFolder("dot-dest")

        val outcome = files.copyOrMove(listOf(FileOperationSource.Archived(archive, "sub")), OperationDestination.Directory(destination)).single()

        assertTrue("outcome=$outcome", outcome.succeeded)
        assertArrayEquals(payload(7, seed = 2), File(destination, "sub/b.txt").readBytes())
    }

    @Test
    fun listAndOpen_zipWhoseEntriesStartWithDot_readTheEntriesAtTheTop() = runTest {
        val archive = tempFolder.newFile("dot.zip")
        java.util.zip.ZipOutputStream(archive.outputStream()).use { zip ->
            listOf("./a.txt" to payload(5, seed = 1), "./sub/b.txt" to payload(7, seed = 2)).forEach { (name, bytes) ->
                zip.putNextEntry(java.util.zip.ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }

        assertEquals(listOf("a.txt", "sub"), archives.list(archive).entries.map { it.path })
        assertArrayEquals(payload(7, seed = 2), archives.open(archive, "sub/b.txt"))
    }

    @Test
    fun extract_entriesWithCharactersSharedStorageRefuses_landWithThoseCharactersReplaced() = runTest {
        val dir = tempFolder.newFolder("refused")
        val archive = ArchiveFixtures.buildZip(
            File(dir, "mac.zip"),
            mapOf(
                "what?.txt" to payload(3, seed = 1),
                "EP 1: pilot/clip<1>.mp4" to payload(4, seed = 2),
                "a\"b*c|d.txt" to payload(5, seed = 3),
                "ok.txt" to payload(6, seed = 4),
            ),
        )

        val folder = files.extract(archive, password = null).getOrThrow().folder

        assertEquals(setOf("what_.txt", "EP 1_ pilot", "a_b_c_d.txt", "ok.txt"), folder.list().orEmpty().toSet())
        assertArrayEquals(payload(3, seed = 1), File(folder, "what_.txt").readBytes())
        assertArrayEquals(payload(4, seed = 2), File(folder, "EP 1_ pilot/clip_1_.mp4").readBytes())
        assertArrayEquals(payload(6, seed = 4), File(folder, "ok.txt").readBytes())
    }

    @Test
    fun listAndExtract_topLevelEntryWithAColonAfterItsFirstCharacter_keepsTheArchiveWhole() = runTest {
        val dir = tempFolder.newFolder("colon-second")
        val archive = ArchiveFixtures.buildZip(File(dir, "episodes.zip"), mapOf("1: intro.mp4" to payload(3, seed = 1), "ok.txt" to payload(4, seed = 2)))

        val listing = archives.list(archive)
        val folder = files.extract(archive, password = null).getOrThrow().folder

        assertEquals(listOf("1: intro.mp4", "ok.txt"), listing.entries.map { it.path })
        assertFalse(listing.readOnly)
        assertEquals(setOf("1_ intro.mp4", "ok.txt"), folder.list().orEmpty().toSet())
        assertArrayEquals(payload(3, seed = 1), File(folder, "1_ intro.mp4").readBytes())
    }

    @Test
    fun extract_twoEntriesThatReplaceToTheSameName_keepsBoth() = runTest {
        val dir = tempFolder.newFolder("same-safe-name")
        val archive = ArchiveFixtures.buildZip(File(dir, "pair.zip"), mapOf("a?.txt" to payload(3, seed = 1), "a_.txt" to payload(4, seed = 2)))

        val folder = files.extract(archive, password = null).getOrThrow().folder

        val contents = folder.listFiles().orEmpty().map { it.readBytes().toList() }.toSet()
        assertEquals(setOf(payload(3, seed = 1).toList(), payload(4, seed = 2).toList()), contents)
        assertTrue(folder.list().orEmpty().none(::refusedBySharedStorage))
    }

    @Test
    fun copyOrMove_archivedAndContentSourcesWithRefusedCharacters_landUnderReplacedNames() = runTest {
        val archive = ArchiveFixtures.buildZip(tempFolder.newFile("named.zip"), mapOf("what?.txt" to payload(3, seed = 1), "Season 1: pilot/x.txt" to payload(2, seed = 5)))
        val content = FileOperationSource.Content(TestMediaContentProvider.register("colon", "a:b.pdf", payload(4, seed = 2)).toString(), "a:b.pdf")
        val destination = tempFolder.newFolder("named-dest")

        val outcomes = files.copyOrMove(
            listOf(FileOperationSource.Archived(archive, "what?.txt"), FileOperationSource.Archived(archive, "Season 1: pilot"), content),
            OperationDestination.Directory(destination),
        )

        assertTrue("outcomes=$outcomes", outcomes.all { it.succeeded })
        assertEquals(listOf("what_.txt", "Season 1_ pilot", "a_b.pdf"), outcomes.map { it.destinationName })
        assertArrayEquals(payload(3, seed = 1), File(destination, "what_.txt").readBytes())
        assertArrayEquals(payload(2, seed = 5), File(destination, "Season 1_ pilot/x.txt").readBytes())
        assertArrayEquals(payload(4, seed = 2), File(destination, "a_b.pdf").readBytes())
    }

    @Test
    fun trashAndRestore_anArchivedEntryWithARefusedCharacter_writeOnlyNamesSharedStorageAccepts() = runTest {
        val dir = tempFolder.newFolder("trash-named")
        val archive = ArchiveFixtures.buildZip(File(dir, "named.zip"), mapOf("what?.txt" to payload(3, seed = 1), "keep.txt" to payload(2)))
        val trash = TrashRepository(context, archives) { 1L }

        val trashed = trash.delete(listOf(FileOperationSource.Archived(archive, "what?.txt"))).single()
        val trashDir = File(Environment.getExternalStorageDirectory(), ".clip_trash")
        val trashNames = namesUnder(trashDir)
        val restored = trash.restore((trashed as TrashOutcome.Trashed).entry.id).getOrThrow()

        assertTrue("trash=$trashNames", trashNames.none(::refusedBySharedStorage))
        assertEquals(File(dir, "what_.txt"), restored)
        assertArrayEquals(payload(3, seed = 1), restored.readBytes())
    }
}
