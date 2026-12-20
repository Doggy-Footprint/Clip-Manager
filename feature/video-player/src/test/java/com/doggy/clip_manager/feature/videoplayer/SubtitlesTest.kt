package com.doggy.clip_manager.feature.videoplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.charset.Charset

class SubtitlesTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val twoCues = """
        1
        00:00:01,000 --> 00:00:02,500
        첫 번째 자막

        2
        00:00:03,000 --> 00:00:04,000
        Second line
    """.trimIndent()

    @Test
    fun parse_readsIndexedCuesInOrder() {
        assertEquals(
            listOf(SubtitleCue(1_000, 2_500, "첫 번째 자막"), SubtitleCue(3_000, 4_000, "Second line")),
            parseSrt(twoCues),
        )
    }

    @Test
    fun parse_utf8WithBomAndCrLf_matchesPlainUtf8() {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + twoCues.replace("\n", "\r\n").toByteArray()

        assertEquals(parseSrt(twoCues), parseSrt(decodeSubtitle(bom)))
    }

    @Test
    fun parse_keepsEveryLineOfAMultiLineCueAndStripsMarkup() {
        val srt = """
            1
            01:02:03,040 --> 01:02:05,000
            {\an8}<i>위쪽</i>
            <font color="#ffff00">두 번째 줄</font>
        """.trimIndent()

        assertEquals(listOf(SubtitleCue(3_723_040, 3_725_000, "위쪽\n두 번째 줄")), parseSrt(srt))
    }

    @Test
    fun parse_skipsMalformedBlocksAndKeepsTheRest() {
        val srt = """
            1
            00:00:0x,000 --> 00:00:02,000
            bad timing

            2
            00:00:05,000 --> 00:00:04,000
            ends before it starts

            3
            00:00:06,000 --> 00:00:07,000

            garbage without timing

            4
            00:00:08,000 --> 00:00:09,000
            kept
        """.trimIndent()

        assertEquals(listOf(SubtitleCue(8_000, 9_000, "kept")), parseSrt(srt))
    }

    @Test
    fun parse_cuesWithoutBlankLineBetween_doNotSwallowTheNextIndex() {
        val srt = "1\n00:00:01,000 --> 00:00:02,000\nA\n2\n00:00:03.5 --> 00:00:04,000\nB\n"

        assertEquals(listOf(SubtitleCue(1_000, 2_000, "A"), SubtitleCue(3_500, 4_000, "B")), parseSrt(srt))
    }

    @Test
    fun decode_legacyKoreanFile_fallsBackFromUtf8() {
        val bytes = "1\n00:00:01,000 --> 00:00:02,000\n한국어 자막\n".toByteArray(Charset.forName("EUC-KR"))

        assertEquals("한국어 자막", parseSrt(decodeSubtitle(bytes)).single().text)
    }

    @Test
    fun textAt_showsTheCueOnlyInsideItsInterval() {
        val track = SubtitleTrack(parseSrt(twoCues))

        assertNull(track.textAt(999))
        assertEquals("첫 번째 자막", track.textAt(1_000))
        assertEquals("첫 번째 자막", track.textAt(2_499))
        assertNull(track.textAt(2_500))
        assertEquals("Second line", track.textAt(3_500))
        assertNull(track.textAt(10_000))
    }

    @Test
    fun textAt_overlappingCues_stackInStartOrder() {
        val track = SubtitleTrack(listOf(SubtitleCue(2_000, 6_000, "late"), SubtitleCue(1_000, 5_000, "early")))

        assertEquals("early\nlate", track.textAt(3_000))
    }

    @Test
    fun decode_utf16LittleEndianWithBom_theNotepadUnicodeFile() {
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + oneCue("안녕하세요").toByteArray(Charsets.UTF_16LE)

        assertEquals("안녕하세요", parseSrt(decodeSubtitle(bytes)).single().text)
    }

    @Test
    fun decode_utf16BigEndianWithBom() {
        val bytes = byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + oneCue("안녕하세요").toByteArray(Charsets.UTF_16BE)

        assertEquals("안녕하세요", parseSrt(decodeSubtitle(bytes)).single().text)
    }

    @Test
    fun decode_utf16WithoutBom_isRecognisedByItsZeroBytes() {
        val text = oneCue("가나다라마바사아자차카타파하 가나다라마바사아자차카타파하")

        assertEquals(parseSrt(text), parseSrt(decodeSubtitle(text.toByteArray(Charsets.UTF_16LE))))
        assertEquals(parseSrt(text), parseSrt(decodeSubtitle(text.toByteArray(Charsets.UTF_16BE))))
    }

    @Test
    fun sidecar_loadsSrtWithTheVideoBaseName() {
        val video = temp.newFile("movie.mp4")
        temp.newFile("movie.srt").writeText(twoCues)
        temp.newFile("other.srt").writeText(twoCues.replace("Second", "Other"))

        assertEquals("Second line", loadSidecarSubtitles(video.path, "ko").single().track.textAt(3_500))
    }

    @Test
    fun sidecar_missingOrEmptyGivesNoTrack() {
        val video = temp.newFile("lonely.mp4")
        assertEquals(emptyList<ExternalSubtitles>(), loadSidecarSubtitles(video.path, "ko"))

        temp.newFile("lonely.srt").writeText("not a subtitle")
        assertEquals(emptyList<ExternalSubtitles>(), loadSidecarSubtitles(video.path, "ko"))
    }

    @Test
    fun sidecar_utf16FileWithBom_loads() {
        val video = temp.newFile("movie.mp4")
        temp.newFile("movie.srt").writeBytes(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + oneCue("안녕하세요").toByteArray(Charsets.UTF_16LE))

        assertEquals("안녕하세요", loadSidecarSubtitles(video.path, "ko").single().track.textAt(1_000))
    }

    @Test
    fun sidecar_withALanguageCode_isFound() {
        val video = temp.newFile("movie.mp4")
        temp.newFile("movie.ko.srt").writeText(oneCue("한국어"))

        assertEquals(listOf("movie.ko.srt"), loadSidecarSubtitles(video.path, "en").map { it.key })
    }

    @Test
    fun sidecars_putTheDeviceLanguageFirst_thenThePlainName_thenTheRestByName() {
        val video = temp.newFile("movie.mp4")
        listOf("movie.srt", "movie.en.srt", "movie.ko.srt", "movie.jpn.srt").forEach { temp.newFile(it).writeText(oneCue(it)) }

        assertEquals(
            listOf("movie.ko.srt", "movie.srt", "movie.en.srt", "movie.jpn.srt"),
            loadSidecarSubtitles(video.path, "ko").map { it.key },
        )
        assertEquals(
            listOf("movie.jpn.srt", "movie.srt", "movie.en.srt", "movie.ko.srt"),
            loadSidecarSubtitles(video.path, "ja").map { it.key },
        )
        assertEquals(
            listOf("movie.srt", "movie.en.srt", "movie.jpn.srt", "movie.ko.srt"),
            loadSidecarSubtitles(video.path, "fr").map { it.key },
        )
    }

    @Test
    fun sidecars_threeLetterAndRegionalCodesCount_otherSuffixesDoNot() {
        val video = temp.newFile("movie.mp4")
        listOf("movie.kor.srt", "movie.en-US.srt", "movie.part2.srt", "movie.forced.srt", "moviex.ko.srt", "other.ko.srt")
            .forEach { temp.newFile(it).writeText(oneCue(it)) }

        assertEquals(listOf("movie.kor.srt", "movie.en-US.srt"), loadSidecarSubtitles(video.path, "ko").map { it.key })
    }

    @Test
    fun sidecarsInEveryFormat_rankEachTrackByItsLanguage() {
        val video = temp.newFile("movie.mp4")
        temp.newFile("movie.smi").writeBytes(koreanAndEnglishSami)
        temp.newFile("movie.en.vtt").writeText("WEBVTT\n\n00:00:01.000 --> 00:00:04.000\nfrom vtt\n")
        temp.newFile("movie.ass").writeText(
            "[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n" +
                "Dialogue: 0,0:00:01.00,0:00:04.00,Default,,0,0,0,,from ass\n",
        )

        val korean = loadSidecarSubtitles(video.path, "ko")

        assertEquals(listOf("movie.smi#KRCC", "movie.ass", "movie.en.vtt", "movie.smi#ENCC"), korean.map { it.key })
        assertEquals(listOf("movie.smi · 한국어", "movie.ass", "movie.en.vtt", "movie.smi · 영어"), korean.map { it.label })
        assertEquals(listOf("안녕하세요", "from ass", "from vtt", "Hello there"), korean.map { it.track.textAt(2_000) })
        assertEquals(
            listOf("movie.en.vtt", "movie.smi#ENCC", "movie.ass", "movie.smi#KRCC"),
            loadSidecarSubtitles(video.path, "en").map { it.key },
        )
    }

    @Test
    fun sortedByLanguage_putsTheDeviceLanguageFirst_thenNoLanguage_thenTheRestInTheirOrder() {
        val tracks = listOf("en", null, "ja", "ko", null).mapIndexed { i, language ->
            ExternalSubtitles(key = "$i", label = "$i", language = language, track = SubtitleTrack(emptyList()))
        }

        assertEquals(listOf("3", "1", "4", "0", "2"), tracks.sortedByLanguage("ko").map { it.key })
        assertEquals(listOf("2", "1", "4", "0", "3"), tracks.sortedByLanguage("ja-JP").map { it.key })
        assertEquals(listOf("1", "4", "0", "2", "3"), tracks.sortedByLanguage("fr").map { it.key })
    }

    private fun oneCue(text: String) = "1\r\n00:00:01,000 --> 00:00:04,000\r\n$text\r\n"
}
