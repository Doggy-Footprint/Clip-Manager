package com.doggy.clip_manager.feature.editor.engine

import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class OutputNamingTest {

    private val zone: ZoneId = ZoneId.of("Asia/Seoul")
    private val nowMillis: Long =
        ZonedDateTime.of(2026, 9, 17, 13, 5, 9, 0, zone).toInstant().toEpochMilli()

    @Test
    fun outputFileFor_noCollisionUsesTimestampedName() {
        val result = OutputNaming.outputFileFor(
            input = File("/d/clip.mkv"),
            extension = "mp4",
            nowMillis = nowMillis,
            zone = zone,
            exists = { false },
        )

        assertEquals(File("/d/clip_edit_20260917_130509.mp4"), result)
    }

    @Test
    fun outputFileFor_baseAndFirstSuffixTakenAppendsNextIndex() {
        val taken = setOf(
            File("/d/clip_edit_20260917_130509.mp4"),
            File("/d/clip_edit_20260917_130509_1.mp4"),
        )

        val result = OutputNaming.outputFileFor(
            input = File("/d/clip.mkv"),
            extension = "mp4",
            nowMillis = nowMillis,
            zone = zone,
            exists = { taken.contains(it) },
        )

        assertEquals(File("/d/clip_edit_20260917_130509_2.mp4"), result)
    }

    @Test
    fun outputFileFor_onlyLastExtensionIsStripped() {
        val result = OutputNaming.outputFileFor(
            input = File("/d/my.video.v2.mp4"),
            extension = "mp4",
            nowMillis = nowMillis,
            zone = zone,
            exists = { false },
        )

        assertEquals(File("/d/my.video.v2_edit_20260917_130509.mp4"), result)
    }

    @Test
    fun outputFileFor_usesTheExtensionOfTheWrittenContainer() {
        val result = OutputNaming.outputFileFor(
            input = File("/d/clip.mkv"),
            extension = "webm",
            nowMillis = nowMillis,
            zone = zone,
            exists = { false },
        )

        assertEquals(File("/d/clip_edit_20260917_130509.webm"), result)
    }

    @Test
    fun outputFileFor_aLongKoreanNameIsShortenedToWhatTheDiskAllows() {
        val taken = mutableSetOf<File>()
        val names = List(12) {
            OutputNaming.outputFileFor(File("/d", "가".repeat(80) + ".mp4"), "webm", nowMillis, zone, taken::contains).also { taken += it }.name
        }

        assertEquals(emptyList<String>(), names.filter { it.toByteArray().size > 255 })
        assertEquals("가".repeat(76) + "_edit_20260917_130509.webm", names.first())
        assertEquals("가".repeat(75) + "_edit_20260917_130509_11.webm", names.last())
    }

    @Test
    fun outputFileFor_shorteningNeverSplitsAnEmoji() {
        val result = OutputNaming.outputFileFor(File("/d", "a" + "😀".repeat(60) + ".mp4"), "mp4", nowMillis, zone) { false }

        assertEquals("a" + "😀".repeat(57) + "_edit_20260917_130509.mp4", result.name)
    }
}
