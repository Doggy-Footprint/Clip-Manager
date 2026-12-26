package com.doggy.clip_manager.feature.audioplayer

import android.graphics.BitmapFactory
import android.graphics.Color
import com.doggy.clip_manager.core.data.operation.ArchiveException
import com.doggy.clip_manager.core.data.operation.ArchiveFailure
import com.doggy.clip_manager.core.model.FileOperationSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32

internal fun srt(vararg lines: Pair<Int, String>): String =
    lines.joinToString("\n") { (second, text) -> "1\n00:00:%02d,000 --> 00:00:%02d,500\n%s\n".format(second, second, text) }

internal fun withEntriesMarkedEncrypted(zip: File): File = zip.apply {
    val bytes = ByteBuffer.wrap(readBytes()).order(ByteOrder.LITTLE_ENDIAN)
    for (at in 0..bytes.limit() - 4) {
        when (bytes.getInt(at)) {
            0x04034b50 -> bytes.put(at + 6, (bytes.get(at + 6).toInt() or 1).toByte())
            0x02014b50 -> bytes.put(at + 8, (bytes.get(at + 8).toInt() or 1).toByte())
        }
    }
    writeBytes(bytes.array())
}

private fun zip64EndDeclaring(name: String, entries: Long, recordSize: Long = 44): File = fileOf(
    name,
    ByteBuffer.allocate(56 + 20 + 22).order(ByteOrder.LITTLE_ENDIAN)
        .putInt(0x06064b50).putLong(recordSize).putInt(0).putLong(0).putLong(entries).putLong(entries).putLong(0).putLong(0)
        .putInt(0x07064b50).putInt(0).putLong(0).putInt(1)
        .putInt(0x06054b50).putInt(0).putShort(1).putShort(1).putInt(0).putInt(0).putShort(0)
        .array(),
)

private fun pngDeclaring(width: Int, height: Int): ByteArray {
    val header = ByteBuffer.allocate(17).put("IHDR".toByteArray()).putInt(width).putInt(height).put(byteArrayOf(8, 2, 0, 0, 0)).array()
    val crc = CRC32().apply { update(header) }.value.toInt()
    return ByteBuffer.allocate(8 + 4 + 17 + 4).put(hex("89504e470d0a1a0a")).putInt(13).put(header).putInt(crc).array() + picture(Color.RED).drop(33)
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class VoiceArchivesTest {
    private val bed = AudioTestBed()
    private val voices = bed.voices
    private val sound = "sound".toByteArray()

    private fun track(zip: File, path: String) = FileOperationSource.Archived(zip, path)

    private fun voice(zip: File, path: String, choice: Subtitle? = null): TrackVoice =
        runBlocking { voices.observeVoice(track(zip, path), flowOf(choice)).first() }

    private fun failureOf(zip: File): ArchiveFailure =
        assertThrows(ArchiveException::class.java) { runBlocking { voices.work(FileOperationSource.Local(zip)) } }.failure

    @Test
    fun aWork_holdsTracksOfEveryFolderWithoutSystemCopies() {
        val zip = zipOf("work.zip", "01.mp3" to sound, "disc2/02.mp3" to sound, "__MACOSX/01.mp3" to sound, "disc2/._02.mp3" to sound, "art/1.png" to sound)

        val work = runBlocking { voices.work(FileOperationSource.Local(zip)) }

        assertEquals(listOf("01.mp3", "02.mp3"), work.tracks.map { it.source.name })
        assertEquals(1, work.pictures.size)
        assertTrue(runBlocking { voices.holdsAudio(zip) })
    }

    @Test
    fun aZipWithoutAudio_holdsNone() {
        assertFalse(runBlocking { voices.holdsAudio(zipOf("not.zip", "readme.txt" to sound, "a/b.png" to sound)) })
    }

    @Test
    fun damagedAndEncryptedZips_failWithTheirReason() {
        assertEquals(ArchiveFailure.CORRUPT, failureOf(fileOf("empty.zip", ByteArray(0))))
        assertEquals(ArchiveFailure.CORRUPT, failureOf(fileOf("text.zip", ByteArray(100_000) { 'a'.code.toByte() })))
        assertEquals(ArchiveFailure.CORRUPT, failureOf(zipOf("cut.zip", "01.mp3" to sound).apply { writeBytes(readBytes().dropLast(30).toByteArray()) }))
        assertEquals(ArchiveFailure.PASSWORD_REQUIRED, failureOf(withEntriesMarkedEncrypted(zipOf("locked.zip", "01.mp3" to sound))))
    }

    @Test
    fun aZipWithTooManyEntries_isRefusedBeforeItsEntriesAreRead() {
        val crowded = zipOf("crowded.zip", *Array(MAX_ZIP_ENTRIES + 1) { "$it.mp3" to ByteArray(0) })
        val allowed = zipOf("allowed.zip", *Array(3_000) { "$it.mp3" to ByteArray(0) })

        assertEquals(ArchiveFailure.TOO_LARGE, failureOf(crowded))
        assertEquals(3_000, runBlocking { voices.work(FileOperationSource.Local(allowed)) }.tracks.size)
    }

    @Test
    fun zip64RecordsThatClaimImpossibleSizes_areRefused() {
        assertEquals(ArchiveFailure.TOO_LARGE, failureOf(zip64EndDeclaring("claims.zip", entries = 1L shl 40)))
        assertEquals(ArchiveFailure.CORRUPT, failureOf(zip64EndDeclaring("negative.zip", entries = -1)))
        assertEquals(ArchiveFailure.CORRUPT, failureOf(zip64EndDeclaring("record.zip", entries = 1, recordSize = Int.MAX_VALUE.toLong())))
    }

    @Test
    fun aZipWithEndlessFolders_stopsAtTheFolderLimit() {
        val zip = zipOf("folders.zip", *Array(MAX_WORK_FOLDERS * 2) { "%04d/a.mp3".format(it) to sound })

        assertEquals(MAX_WORK_FOLDERS - 1, runBlocking { voices.work(FileOperationSource.Local(zip)) }.tracks.size)
    }

    @Test
    fun theKoreanSubtitle_isReadFirstAndTheChosenOneAfterAChoice() {
        val zip = zipOf(
            "work.zip",
            "01.mp3" to sound,
            "01.ko.srt" to srt(1 to "안녕").toByteArray(charset("x-windows-949")),
            "sub/01.ja.srt" to srt(1 to "こんにちは").toByteArray(charset("windows-31j")),
        )

        val first = voice(zip, "01.mp3")

        assertEquals(listOf(SubtitleLine(1_000, "안녕")), first.lines)
        assertEquals(listOf("ko", "ja"), first.subtitles.map { it.language })
        assertEquals(listOf(SubtitleLine(1_000, "こんにちは")), voice(zip, "01.mp3", first.subtitles[1]).lines)
    }

    @Test
    fun aChosenLanguage_staysForTheNextTrack() {
        val zip = zipOf(
            "work.zip",
            "01.mp3" to sound,
            "02.mp3" to sound,
            "03.mp3" to sound,
            "02.ko.srt" to srt(1 to "둘").toByteArray(),
            "02.ja.srt" to srt(1 to "に").toByteArray(),
            "03.ko.srt" to srt(1 to "셋").toByteArray(),
        )
        val japanese = Subtitle("01.ja.srt", "ja")

        assertEquals("02.ja.srt", voice(zip, "02.mp3", japanese).subtitle?.path)
        assertEquals("03.ko.srt", voice(zip, "03.mp3", japanese).subtitle?.path)
        assertNull(voice(zip, "01.mp3", japanese).subtitle)
    }

    @Test
    fun aHugeSubtitle_isLeftOutAndASmallOneIsUsed() {
        val zip = zipOf("work.zip", "01.mp3" to sound, "01.ko.srt" to ByteArray(MAX_SUBTITLE_BYTES + 1) { ' '.code.toByte() }, "01.srt" to srt(1 to "작다").toByteArray())

        assertEquals(listOf(SubtitleLine(1_000, "작다")), voice(zip, "01.mp3").lines)
    }

    @Test
    fun picturesTooLargeToKeepInMemory_areSkipped() {
        val zip = zipOf("work.zip", "01.mp3" to sound, "1.png" to pngDeclaring(60_000, 60_000), "2.png" to ByteArray(33 * 1024 * 1024))

        assertNull(runBlocking { bed.covers.bitmap(track(zip, "1.png")) })
        assertNull(runBlocking { bed.covers.bitmap(track(zip, "2.png")) })
    }

    @Test
    fun aLargePicture_isMadeSmaller() {
        val zip = zipOf("work.zip", "big.png" to picture(Color.RED, 5_000, 3_000))

        val bitmap = checkNotNull(runBlocking { bed.covers.bitmap(track(zip, "big.png")) })

        assertTrue("${bitmap.width}x${bitmap.height}", bitmap.width < 2_048 && bitmap.height < 2_048)
    }

    @Test
    fun theFirstPicture_isTheCoverAndAllOfThemAreOffered() {
        val zip = zipOf("work.zip", "01.mp3" to sound, "art/10.png" to picture(Color.BLUE), "art/2.png" to picture(Color.RED, 1_500, 1_500))

        val voice = runBlocking { voices.observeVoice(track(zip, "01.mp3"), flowOf(null)).first { it.cover != null } }

        val cover = checkNotNull(voice.cover)
        val decoded = checkNotNull(BitmapFactory.decodeByteArray(cover, 0, cover.size))
        assertTrue("${decoded.width}", decoded.width < 512)
        assertTrue(Color.red(decoded.getPixel(5, 5)) > 200 && Color.blue(decoded.getPixel(5, 5)) < 50)
        assertEquals(listOf("2.png", "10.png"), voice.pictures.map { it.name })
    }

    @Test
    fun aDamagedZip_givesATrackNoVoice() {
        val broken = fileOf("broken.zip", ByteArray(500))

        assertNull(runBlocking { voices.observeVoice(track(broken, "01.mp3"), flowOf(null)).firstOrNull() })
    }
}
