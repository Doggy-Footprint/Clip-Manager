package com.doggy.clip_manager.core.data.operation

import android.system.ErrnoException
import android.system.OsConstants
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.CancellationException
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
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArchiveEditFailureTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val keptBytes = "kept-content".repeat(200).toByteArray()

    private fun zipIn(folder: File): File =
        ArchiveFixtures.buildZip(File(folder, "edit.zip"), mapOf("kept.txt" to keptBytes, "gone.txt" to "gone".toByteArray()))

    private fun repositoryWhoseReplaceThrows(error: Exception) = object : ArchiveRepository() {
        override fun beforeReplace(completed: File, original: File) = throw error
    }

    private suspend fun ArchiveRepository.deleteMessage(archive: File): String {
        val error = edit(archive, listOf(ArchiveEdit.Delete("gone.txt"))).exceptionOrNull()
        assertTrue("edit must fail", error != null)
        return userMessageOf(error!!)
    }

    @Test
    fun edit_thatTheVolumeRefusesWhileWriting_namesTheReasonInKorean() = runTest {
        val expected = mapOf(
            OsConstants.ENOSPC to "저장 공간이 부족합니다",
            OsConstants.EROFS to "읽기 전용 저장소에는 쓸 수 없습니다",
            OsConstants.EACCES to "권한이 없어 파일에 접근할 수 없습니다",
        )

        val actual = expected.mapValues { (errno, _) ->
            val failure = IOException("write failed: errno $errno", ErrnoException("write", errno))
            repositoryWhoseReplaceThrows(failure).deleteMessage(zipIn(tempFolder.newFolder()))
        }

        assertEquals(expected, actual)
    }

    @Test
    fun edit_inAFolderThatCannotBeWritten_saysPermissionIsMissing() = runTest {
        val folder = tempFolder.newFolder()
        val archive = zipIn(folder)
        val before = archive.readBytes()
        assertTrue("setup: the folder must refuse writes", folder.setWritable(false, false) && !folder.canWrite())
        try {
            assertEquals("권한이 없어 파일에 접근할 수 없습니다", ArchiveRepository().deleteMessage(archive))
        } finally {
            folder.setWritable(true, false)
        }
        assertArrayEquals(before, archive.readBytes())
    }

    @Test
    fun edit_ofAnArchiveWhoseEntryDataIsDamaged_saysTheArchiveIsCorrupt() = runTest {
        val archive = zipIn(tempFolder.newFolder())
        RandomAccessFile(archive, "rw").use { file ->
            file.seek(26)
            val nameLength = file.read() or (file.read() shl 8)
            val extraLength = file.read() or (file.read() shl 8)
            val dataStart = 30L + nameLength + extraLength
            repeat(8) { offset ->
                file.seek(dataStart + offset)
                val byte = file.read()
                file.seek(dataStart + offset)
                file.write(byte xor 0xFF)
            }
        }

        assertEquals("압축 파일이 손상되었거나 형식이 올바르지 않습니다", ArchiveRepository().deleteMessage(archive))
    }

    @Test
    fun edit_ofAFileThatIsNoZipOrWasCutShort_saysTheArchiveIsCorrupt() = runTest {
        val whole = zipIn(tempFolder.newFolder()).readBytes()
        val damaged = listOf("plain text".toByteArray(), whole.copyOf(whole.size / 2), whole.copyOf(whole.size - 10))

        val messages = damaged.map { bytes -> ArchiveRepository().deleteMessage(File(tempFolder.newFolder(), "damaged.zip").apply { writeBytes(bytes) }) }

        assertEquals(damaged.map { "압축 파일이 손상되었거나 형식이 올바르지 않습니다" }, messages)
    }

    private val tar = ArchiveFixtures.buildTarBytes(linkedMapOf("gone.txt" to "gone".toByteArray(), "kept.txt" to keptBytes))
    private val otherTar = ArchiveFixtures.buildTarBytes(mapOf("other.txt" to "other".toByteArray()))
    private val twoParts = listOf(tar.copyOf(BYTES_OF_THE_FIRST_ENTRY), tar.copyOfRange(BYTES_OF_THE_FIRST_ENTRY, tar.size))

    private fun gzip(bytes: ByteArray): ByteArray = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(bytes) } }.toByteArray()

    private fun xz(bytes: ByteArray): ByteArray = ByteArrayOutputStream().also { out -> XZOutputStream(out, LZMA2Options()).use { it.write(bytes) } }.toByteArray()

    @Test
    fun edit_ofATarWithMoreThanZerosAfterTheLastReadablePart_isRefusedAndChangesNothing() = runTest {
        val (first, second) = twoParts.map(::gzip)
        val secondWithABrokenHeader = second.copyOf().also { it[0] = (it[0].toInt() xor 0xFF).toByte() }
        val archives = mapOf(
            "broken second part.tar.gz" to first + secondWithABrokenHeader,
            "zeros before the second part.tar.gz" to first + ByteArray(PADDING_BYTES) + second,
            "two archives.tar.gz" to gzip(tar) + gzip(otherTar),
            "two archives.tar.xz" to xz(tar) + xz(otherTar),
            "two archives.tar" to tar + otherTar,
            "text at the end.tar.gz" to gzip(tar) + "text".toByteArray(),
            "text at the end.tar.xz" to xz(tar) + "text".toByteArray(),
            "one zero block between archives.tar.gz" to gzip(tar.dropLastWhile { it == 0.toByte() }.toByteArray().paddedToARecord() + ByteArray(PADDING_BYTES) + otherTar),
        )

        val outcomes = archives.mapValues { (name, bytes) ->
            val archive = File(tempFolder.newFolder(), name).apply { writeBytes(bytes) }
            val message = ArchiveRepository().edit(archive, listOf(ArchiveEdit.Delete("gone.txt"))).exceptionOrNull()?.message
            Triple(message, archive.readBytes().contentEquals(bytes), archive.parentFile.list().orEmpty().toList())
        }

        assertEquals(archives.mapValues { (name, _) -> Triple("압축 파일이 손상되었거나 형식이 올바르지 않습니다", true, listOf(name)) }, outcomes)
    }

    private fun ByteArray.paddedToARecord(): ByteArray = copyOf((size + PADDING_BYTES - 1) / PADDING_BYTES * PADDING_BYTES)

    @Test
    fun edit_ofATarWithZerosAfterTheLastPart_keepsTheOtherEntries() = runTest {
        val padding = ByteArray(PADDING_BYTES)
        val archives = mapOf(
            "padded.tar" to tar + padding,
            "padded.tar.gz" to gzip(tar) + padding,
            "two parts.tar.gz" to twoParts.map(::gzip).reduce(ByteArray::plus) + padding,
            "padded.tar.xz" to xz(tar) + padding,
            "two parts.tar.xz" to twoParts.map(::xz).reduce(ByteArray::plus) + padding,
        )

        val kept = archives.mapValues { (name, bytes) ->
            val archive = File(tempFolder.newFolder(), name).apply { writeBytes(bytes) }
            val repository = ArchiveRepository()
            repository.edit(archive, listOf(ArchiveEdit.Delete("gone.txt"))).getOrThrow()
            repository.list(archive).entries.map { it.path } to repository.open(archive, "kept.txt").decodeToString()
        }

        assertEquals(archives.mapValues { listOf("kept.txt") to keptBytes.decodeToString() }, kept)
    }

    @Test
    fun edit_besideASparseFile_namesTheReasonAndChangesNothing() = runTest {
        val archive = HostileTarFixtures.tarWithASparseFile(tempFolder.newFile("disk.tar"), segments = 4)
        val before = archive.readBytes()

        val error = ArchiveRepository().edit(archive, listOf(ArchiveEdit.Paste("", "new.txt", tempFolder.newFile("new.txt")))).exceptionOrNull()

        assertEquals("빈 구간을 생략해 저장한 파일이 들어 있어 수정할 수 없습니다", error?.message)
        assertArrayEquals(before, archive.readBytes())
    }

    @Test(expected = CancellationException::class)
    fun edit_cancelledWhileReplacing_staysCancelled() = runTest {
        repositoryWhoseReplaceThrows(CancellationException("stop")).edit(zipIn(tempFolder.newFolder()), listOf(ArchiveEdit.Delete("gone.txt")))
    }

    private companion object {
        const val BYTES_OF_THE_FIRST_ENTRY = 1024
        const val PADDING_BYTES = 512
    }
}
