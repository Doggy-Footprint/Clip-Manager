package com.doggy.clip_manager.core.data.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ZipNameCharsetTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()
    private val files by lazy { FileOperationRepository(context, archives) }

    private fun zipNamedIn(charset: Charset, target: File): File {
        ZipOutputStream(target.outputStream(), charset).use { zip ->
            zip.putNextEntry(ZipEntry("사진/한글.txt"))
            zip.write("hi".toByteArray())
            zip.closeEntry()
        }
        return target
    }

    private fun windowsZip(): File = zipNamedIn(Charset.forName("x-windows-949"), File(tempFolder.root, "windows.zip"))

    private fun unflaggedUtf8Zip(): File {
        val zip = zipNamedIn(Charsets.UTF_8, File(tempFolder.root, "mac.zip"))
        val bytes = zip.readBytes()
        for (i in 0 until bytes.size - 4) {
            val signature = bytes.copyOfRange(i, i + 4).toList()
            val flagsAt = when (signature) {
                LOCAL_HEADER -> i + 6
                CENTRAL_HEADER -> i + 8
                else -> continue
            }
            bytes[flagsAt + 1] = (bytes[flagsAt + 1].toInt() and UTF8_FLAG_HIGH_BYTE.inv()).toByte()
        }
        zip.writeBytes(bytes)
        return zip
    }

    @Test
    fun list_ofAZipNamedInCp949_showsTheKoreanNames() = runTest {
        val zip = windowsZip()

        assertEquals(listOf("사진"), archives.list(zip).entries.map { it.path })
        assertEquals(listOf("사진/한글.txt"), archives.list(zip, "사진").entries.map { it.path })
    }

    @Test
    fun open_ofAnEntryNamedInCp949_readsItsBytes() = runTest {
        assertEquals("hi", archives.open(windowsZip(), "사진/한글.txt").decodeToString())
    }

    @Test
    fun extract_ofAZipNamedInCp949_writesTheKoreanNames() = runTest {
        val folder = files.extract(windowsZip(), password = null).getOrThrow()

        assertEquals("hi", File(folder, "사진/한글.txt").readText())
    }

    @Test
    fun list_ofAZipNamedInUtf8WithoutTheUtf8Flag_showsTheKoreanNames() = runTest {
        assertEquals(listOf("사진/한글.txt"), archives.list(unflaggedUtf8Zip(), "사진").entries.map { it.path })
    }

    private companion object {
        val LOCAL_HEADER = listOf<Byte>(0x50, 0x4b, 0x03, 0x04)
        val CENTRAL_HEADER = listOf<Byte>(0x50, 0x4b, 0x01, 0x02)
        const val UTF8_FLAG_HIGH_BYTE = 0x08
    }
}
