package com.doggy.clip_manager.core.data.operation

import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.tukaani.xz.LZMA2InputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SevenZMemoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val archives = ArchiveRepository()
    private val operations by lazy { FileOperationRepository(ApplicationProvider.getApplicationContext(), archives) }

    private fun withDictionary(dictionaryByte: Byte): File {
        val archive = ArchiveFixtures.build7z(File(tempFolder.newFolder(), "huge-dictionary.7z"), mapOf("a.txt" to "hi".toByteArray()))
        val bytes = archive.readBytes()
        val start = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val headerAt = START_HEADER_SIZE + start.getLong(NEXT_HEADER_OFFSET_AT).toInt()
        val headerSize = start.getLong(NEXT_HEADER_SIZE_AT).toInt()
        val header = bytes.copyOfRange(headerAt, headerAt + headerSize)
        val coder = header.indices.last { i -> i + 3 < header.size && header.copyOfRange(i, i + 3).contentEquals(LZMA2_CODER) }
        bytes[headerAt + coder + 3] = dictionaryByte
        start.putInt(NEXT_HEADER_CRC_AT, crc32(bytes, headerAt, headerSize))
        start.putInt(START_HEADER_CRC_AT, crc32(bytes, NEXT_HEADER_OFFSET_AT, START_HEADER_SIZE - NEXT_HEADER_OFFSET_AT))
        archive.writeBytes(bytes)
        return archive
    }

    private fun withHugeDictionary(): File = withDictionary(DICTIONARY_OF_1_5_GB)

    private fun crc32(bytes: ByteArray, from: Int, length: Int): Int = CRC32().apply { update(bytes, from, length) }.value.toInt()

    @Test
    fun list_ofA7zWhoseDictionaryOutgrowsTheHeap_stillShowsItsEntries() = runTest {
        assertEquals(listOf("a.txt"), archives.list(withHugeDictionary()).entries.map { it.path })
    }

    @Test
    fun open_ofAnEntryWhoseDictionaryOutgrowsTheHeap_failsWithTheMemoryReason() = runTest {
        val failure = try {
            archives.open(withHugeDictionary(), "a.txt")
            null
        } catch (e: ArchiveException) {
            e
        }

        assertEquals("메모리가 부족해 열 수 없습니다", failure?.message)
    }

    @Test
    fun extract_ofA7zWhoseDictionaryOutgrowsTheHeap_failsWithTheMemoryReason() = runTest {
        val failure = operations.extract(withHugeDictionary(), password = null).exceptionOrNull()

        assertEquals("메모리가 부족해 열 수 없습니다", failure?.message)
    }

    @Test
    fun open_ofA7zipUltraArchive_readsItsBytes() = runTest {
        assertEquals("hi", archives.open(withDictionary(DICTIONARY_OF_64_MIB), "a.txt").decodeToString())
    }

    @Test
    fun memoryLimit_ofA128MbHeap_admitsThe64MibDictionaryOf7zipUltra() {
        assertTrue(LZMA2InputStream.getMemoryUsage(64 * MIB) <= sevenZMemoryLimitKb(128L * MIB))
    }

    @Test
    fun memoryLimit_ofA512MbHeap_refusesA1_5GbDictionary() {
        assertTrue(LZMA2InputStream.getMemoryUsage(1536 * MIB) > sevenZMemoryLimitKb(512L * MIB))
    }

    private companion object {
        const val START_HEADER_SIZE = 32
        const val START_HEADER_CRC_AT = 8
        const val NEXT_HEADER_OFFSET_AT = 12
        const val NEXT_HEADER_SIZE_AT = 20
        const val NEXT_HEADER_CRC_AT = 28
        const val DICTIONARY_OF_1_5_GB: Byte = 37
        const val DICTIONARY_OF_64_MIB: Byte = 28
        const val MIB = 1024 * 1024
        val LZMA2_CODER = byteArrayOf(0x21, 0x21, 0x01)
    }
}
