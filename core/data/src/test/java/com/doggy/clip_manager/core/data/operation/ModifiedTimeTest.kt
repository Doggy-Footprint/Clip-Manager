package com.doggy.clip_manager.core.data.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import java.util.Date
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val NEW_YEAR_2020 = 1_577_836_800_000L
private const val DAY = 86_400_000L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ModifiedTimeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()
    private val operations = FileOperationRepository(context, archives)

    private fun File.agedTo(millis: Long): File = apply { setLastModified(millis) }

    private fun timesUnder(root: File): Map<String, Long> =
        root.walkTopDown().associate { it.relativeTo(root).invariantSeparatorsPath to it.lastModified() }

    @Test
    fun copy_ofAFile_keepsItsModifiedTime() = runTest {
        val old = File(tempFolder.newFolder("src"), "old.txt").apply { writeText("old") }.agedTo(NEW_YEAR_2020)
        val destination = tempFolder.newFolder("dest")

        operations.copyOrMove(listOf(FileOperationSource.Local(old)), OperationDestination.Directory(destination))

        assertEquals(NEW_YEAR_2020, File(destination, "old.txt").lastModified())
    }

    @Test
    fun move_toAnotherVolume_keepsTheModifiedTime() = runTest {
        val acrossVolumes = object : FileOperationRepository(context, archives) {
            override fun moveWithinVolume(from: File, to: File): Boolean = false
        }
        val old = File(tempFolder.newFolder("card"), "old.txt").apply { writeText("old") }.agedTo(NEW_YEAR_2020)
        val destination = tempFolder.newFolder("internal")

        acrossVolumes.copyOrMove(listOf(FileOperationSource.Local(old)), OperationDestination.Directory(destination), move = true)

        assertEquals(NEW_YEAR_2020, File(destination, "old.txt").lastModified())
    }

    @Test
    fun copy_ofAFolder_keepsTheTimeOfEverythingInside() = runTest {
        val album = tempFolder.newFolder("src", "album")
        File(album, "1.jpg").apply { writeText("1") }.agedTo(NEW_YEAR_2020 + DAY)
        val sub = File(album, "sub").apply { mkdir() }
        File(sub, "2.jpg").apply { writeText("2") }.agedTo(NEW_YEAR_2020 + 2 * DAY)
        sub.agedTo(NEW_YEAR_2020 + 3 * DAY)
        album.agedTo(NEW_YEAR_2020)
        val destination = tempFolder.newFolder("dest")

        operations.copyOrMove(listOf(FileOperationSource.Local(album)), OperationDestination.Directory(destination))

        assertEquals(timesUnder(album), timesUnder(File(destination, "album")))
    }

    @Test
    fun extract_ofAZip_givesEachEntryTheTimeTheArchiveRecorded() = runTest {
        val archive = File(tempFolder.newFolder("zips"), "trip.zip")
        ZipOutputStream(archive.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("sub/").apply { time = NEW_YEAR_2020 + 2 * DAY })
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("sub/b.txt").apply { time = NEW_YEAR_2020 + DAY })
            zip.write("b".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("a.txt").apply { time = NEW_YEAR_2020 })
            zip.write("a".toByteArray())
            zip.closeEntry()
        }

        val folder = operations.extract(archive, password = null).getOrThrow().folder

        assertEquals(
            mapOf("a.txt" to NEW_YEAR_2020, "sub" to NEW_YEAR_2020 + 2 * DAY, "sub/b.txt" to NEW_YEAR_2020 + DAY),
            timesUnder(folder) - "",
        )
    }

    @Test
    fun extract_ofATar_givesEachEntryTheTimeTheArchiveRecorded() = runTest {
        val archive = File(tempFolder.newFolder("tars"), "trip.tar")
        TarArchiveOutputStream(archive.outputStream()).use { tar ->
            tar.putArchiveEntry(TarArchiveEntry("a.txt").apply { size = 1; modTime = Date(NEW_YEAR_2020) })
            tar.write("a".toByteArray())
            tar.closeArchiveEntry()
        }

        val folder = operations.extract(archive, password = null).getOrThrow().folder

        assertEquals(NEW_YEAR_2020, File(folder, "a.txt").lastModified())
    }

    @Test
    fun edit_ofAnArchive_keepsTheTimeOfEveryOtherEntry() = runTest {
        val times = mapOf("sub" to NEW_YEAR_2020 + 2 * DAY, "sub/b.txt" to NEW_YEAR_2020 + DAY, "a.txt" to NEW_YEAR_2020, "drop.txt" to NEW_YEAR_2020)
        val root = tempFolder.newFolder("edited")
        val archives = listOf(datedZip(File(root, "trip.zip"), times), datedSevenZ(File(root, "trip.7z"), times))

        val extracted = archives.associate { archive ->
            this@ModifiedTimeTest.archives.edit(archive, listOf(ArchiveEdit.Delete("drop.txt"))).getOrThrow()
            archive.name to timesUnder(operations.extract(archive, password = null).getOrThrow().folder) - ""
        }

        assertEquals(mapOf("trip.zip" to times - "drop.txt", "trip.7z" to times - "drop.txt"), extracted)
    }

    private fun datedZip(target: File, times: Map<String, Long>): File = target.also { file ->
        ZipOutputStream(file.outputStream()).use { zip ->
            times.forEach { (path, millis) ->
                zip.putNextEntry(ZipEntry(if (path == "sub") "sub/" else path).apply { time = millis })
                zip.closeEntry()
            }
        }
    }

    private fun datedSevenZ(target: File, times: Map<String, Long>): File = target.also { file ->
        SevenZOutputFile(file).use { sevenZ ->
            times.forEach { (path, millis) ->
                sevenZ.putArchiveEntry(SevenZArchiveEntry().apply { name = path; isDirectory = path == "sub"; lastModifiedDate = Date(millis) })
                if (path != "sub") sevenZ.write(path.toByteArray())
                sevenZ.closeArchiveEntry()
            }
        }
    }
}
