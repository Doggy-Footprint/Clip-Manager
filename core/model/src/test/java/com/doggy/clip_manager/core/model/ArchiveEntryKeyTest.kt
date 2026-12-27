package com.doggy.clip_manager.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class ArchiveEntryKeyTest {

    private fun keyInZip(name: String, bytes: ByteArray, level: Int): String {
        val packed = ByteArrayOutputStream()
        ZipOutputStream(packed).use { zip ->
            zip.setLevel(level)
            zip.putNextEntry(ZipEntry(name))
            ByteArrayInputStream(bytes).copyTo(zip)
        }
        val file = File.createTempFile("entry-key", ".zip")
        try {
            file.writeBytes(packed.toByteArray())
            return ZipFile(file).use { zip -> zip.getEntry(name).let { archiveEntryKey(it.crc, it.size) } }
        } finally {
            file.delete()
        }
    }

    private val track = ByteArray(5_000) { (it * 31).toByte() }

    @Test
    fun key_isTheSameForTheSameBytesInAnyZipUnderAnyName() {
        assertEquals(
            keyInZip("01 intro.mp3", track, Deflater.NO_COMPRESSION),
            keyInZip("disc/01.mp3", track, Deflater.BEST_COMPRESSION),
        )
    }

    @Test
    fun key_differsWhenTheBytesOrTheSizeDiffer() {
        val edited = track.copyOf().also { it[4_000] = 99 }
        assertNotEquals(keyInZip("a", track, Deflater.NO_COMPRESSION), keyInZip("a", edited, Deflater.NO_COMPRESSION))
        assertNotEquals(archiveEntryKey(crc = 7, size = 10), archiveEntryKey(crc = 7, size = 11))
    }

    @Test
    fun key_canNotBeAFileFingerprint() {
        val fingerprintShape = Regex("[0-9a-f]{64}")
        for (key in listOf(archiveEntryKey(0, 0), archiveEntryKey(0xFFFFFFFFL, Long.MAX_VALUE))) {
            assertFalse(key, fingerprintShape.matches(key))
        }
    }

    @Test
    fun key_readsACrcThatWasWidenedFromASignedIntTheSameWay() {
        assertEquals(archiveEntryKey(0xFFFFFFFEL, 3), archiveEntryKey(-2L, 3))
    }

    @Test
    fun key_tellsWhetherAnEntryHasItsSize() {
        val key = archiveEntryKey(crc = 7, size = 1_234)
        assertEquals(listOf(1_234L), listOf(1_234L, 234L, 1_235L, 0L).filter { isArchiveEntryKeyOf(key, it, crc = null) })
        assertFalse(isArchiveEntryKeyOf("some fingerprint:1234", 1_234, crc = null))
    }

    @Test
    fun keyOfAnEntryWhoseChecksumIsKnown_isComparedWhole() {
        val key = archiveEntryKey(crc = 7, size = 1_234)

        assertTrue(isArchiveEntryKeyOf(key, 1_234, crc = 7))
        assertFalse(isArchiveEntryKeyOf(key, 1_234, crc = 8))
        assertFalse(isArchiveEntryKeyOf(key, 1_235, crc = 7))
    }
}
