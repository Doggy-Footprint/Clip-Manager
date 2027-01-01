package com.doggy.clip_manager.core.data.operation

import android.system.ErrnoException
import android.system.OsConstants
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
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
        val damaged = listOf("plain text".toByteArray(), ByteArray(0), whole.copyOf(whole.size / 2), whole.copyOf(whole.size - 10))

        val messages = damaged.map { bytes -> ArchiveRepository().deleteMessage(File(tempFolder.newFolder(), "damaged.zip").apply { writeBytes(bytes) }) }

        assertEquals(damaged.map { "압축 파일이 손상되었거나 형식이 올바르지 않습니다" }, messages)
    }

    @Test(expected = CancellationException::class)
    fun edit_cancelledWhileReplacing_staysCancelled() = runTest {
        repositoryWhoseReplaceThrows(CancellationException("stop")).edit(zipIn(tempFolder.newFolder()), listOf(ArchiveEdit.Delete("gone.txt")))
    }
}
