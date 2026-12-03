package com.doggy.clip_manager.core.data.operation

import java.io.File
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.test.runTest
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArchiveOpenSizeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val repository = ArchiveRepository()

    private suspend fun failureOf(archive: File, path: String): Any? =
        when (val error = runCatching { repository.open(archive, path) }.exceptionOrNull()) {
            is ArchiveException -> error.failure
            else -> error
        }

    private fun tarGzClaimingSize(target: File, path: String, payload: ByteArray, claimedOctal: String): File {
        val tar = ArchiveFixtures.buildTarBytes(mapOf(path to payload))
        claimedOctal.padStart(TAR_SIZE_FIELD_BYTES - 1, '0').toByteArray().copyInto(tar, TAR_SIZE_OFFSET)
        tar[TAR_SIZE_OFFSET + TAR_SIZE_FIELD_BYTES - 1] = 0
        " ".repeat(TAR_CHECKSUM_FIELD_BYTES).toByteArray().copyInto(tar, TAR_CHECKSUM_OFFSET)
        val checksum = (0 until TAR_HEADER_BYTES).sumOf { tar[it].toInt() and 0xFF }
        "%06o\u0000 ".format(checksum).toByteArray().copyInto(tar, TAR_CHECKSUM_OFFSET)
        GZIPOutputStream(target.outputStream()).use { it.write(tar) }
        return target
    }

    private fun tarGzOfZeros(target: File, path: String, length: Long): File {
        TarArchiveOutputStream(GZIPOutputStream(target.outputStream())).use { tar ->
            tar.putArchiveEntry(TarArchiveEntry(path).apply { size = length })
            val chunk = ByteArray(COPY_BUFFER_BYTES)
            var left = length
            while (left > 0) {
                val n = minOf(left, chunk.size.toLong()).toInt()
                tar.write(chunk, 0, n)
                left -= n
            }
            tar.closeArchiveEntry()
            tar.finish()
        }
        return target
    }

    @Test
    fun open_V11_tarHeaderClaimingEightGigabytes_failsAsCorruptInsteadOfRunningOutOfMemory() = runTest {
        val archive = tarGzClaimingSize(tempFolder.newFile("fuzzed.tar.gz"), "page.jpg", "tiny".toByteArray(), "77777777777")

        assertEquals(ArchiveFailure.CORRUPT, failureOf(archive, "page.jpg"))
    }

    @Test
    fun open_V11_tarGzEntryPastTheCap_failsAsTooLarge() = runTest {
        val archive = tarGzOfZeros(tempFolder.newFile("bomb.tar.gz"), "page.jpg", OPEN_ENTRY_MAX_BYTES + 1L)

        assertEquals(ArchiveFailure.TOO_LARGE, failureOf(archive, "page.jpg"))
    }

    @Test
    fun open_V11_zipEntryPastTheCap_failsAsTooLarge() = runTest {
        val archive = ArchiveFixtures.buildZip(tempFolder.newFile("bomb.cbz"), mapOf("page.jpg" to ByteArray(OPEN_ENTRY_MAX_BYTES + 1)))

        assertEquals(ArchiveFailure.TOO_LARGE, failureOf(archive, "page.jpg"))
    }

    @Test
    fun open_V11_entryExactlyAtTheCap_returnsEveryByte() = runTest {
        val archive = tarGzOfZeros(tempFolder.newFile("big.tar.gz"), "page.jpg", OPEN_ENTRY_MAX_BYTES.toLong())

        assertEquals(OPEN_ENTRY_MAX_BYTES, repository.open(archive, "page.jpg").size)
    }

    private companion object {
        const val TAR_HEADER_BYTES = 512
        const val TAR_SIZE_OFFSET = 124
        const val TAR_SIZE_FIELD_BYTES = 12
        const val TAR_CHECKSUM_OFFSET = 148
        const val TAR_CHECKSUM_FIELD_BYTES = 8
    }
}
