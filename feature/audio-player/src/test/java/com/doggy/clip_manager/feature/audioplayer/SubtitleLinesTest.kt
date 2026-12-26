package com.doggy.clip_manager.feature.audioplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleLinesTest {
    private fun line(startMs: Long, text: String) = SubtitleLine(startMs, text)

    @Test
    fun srt_givesStartTimesAndText() {
        val srt = """
            1
            00:00:01,000 --> 00:00:03,500
            첫 줄
            이어서

            2
            01:02:03,45 --> 01:02:05,000
            <i>둘째</i> {\an8}줄
        """.trimIndent()

        assertEquals(listOf(line(1_000, "첫 줄\n이어서"), line(3_723_450, "둘째 줄")), parseSubtitle(srt))
    }

    @Test
    fun srtWithoutBlankLines_dropsTheCueNumbers() {
        val srt = "1\r\n00:00:01,000 --> 00:00:02,000\r\n하나\r\n2\r\n00:00:02,000 --> 00:00:03,000\r\n둘"

        assertEquals(listOf(line(1_000, "하나"), line(2_000, "둘")), parseSubtitle(srt))
    }

    @Test
    fun vtt_leavesOutNotesStylesAndTags() {
        val vtt = """
            WEBVTT - work

            NOTE
            번역 메모

            STYLE
            ::cue { color: red }

            intro
            00:01.000 --> 00:02.000 align:start position:10%
            <v 하나>A &amp; B</v>

            00:01:02.250 --> 00:01:03.000
            &lt;속삭임&gt;
        """.trimIndent()

        assertEquals(listOf(line(1_000, "A & B"), line(62_250, "<속삭임>")), parseSubtitle(vtt))
    }

    @Test
    fun lrc_readsEveryTimeTagAndFraction() {
        val lrc = """
            [ti:제목]
            [00:12.34][01:02.5]후렴
            [00:03.120]<00:03.12>처음 <00:04.00>줄
            [00:20.00]
            [1:00:01.00]한 시간 뒤
            [00:30:50]콜론 분수
        """.trimIndent()

        assertEquals(
            listOf(line(3_120, "처음 줄"), line(12_340, "후렴"), line(30_500, "콜론 분수"), line(62_500, "후렴"), line(3_601_000, "한 시간 뒤")),
            parseSubtitle(lrc),
        )
    }

    @Test
    fun lrcOffset_movesEveryLineWithoutGoingBelowZero() {
        assertEquals(listOf(line(0, "하나"), line(1_500, "둘")), parseSubtitle("[offset:+500]\n[00:00.20]하나\n[00:02.00]둘"))
    }

    @Test
    fun linesThatStartTogether_becomeOne() {
        val srt = "1\n00:00:01,000 --> 00:00:02,000\nこんにちは\n\n2\n00:00:01,000 --> 00:00:02,000\n안녕"

        assertEquals(listOf(line(1_000, "こんにちは\n안녕")), parseSubtitle(srt))
    }

    @Test
    fun textWithoutTimes_hasNoLines() {
        assertEquals(emptyList<SubtitleLine>(), parseSubtitle("그냥 글\n[메모] 시간 없음\n --> \n"))
    }

    @Test
    fun aHugeFile_isCutToAKnownNumberOfLinesAndLength() {
        val lines = parseSubtitle((0 until 30_000).joinToString("\n") { "[${it / 60}:${it % 60}.00]${"가".repeat(5)}" } + "\n[00:00.00]" + "나".repeat(100_000))

        assertTrue("${lines.size} lines", lines.size <= 20_000)
        assertTrue(lines.all { it.text.length <= 1_000 })
    }

    @Test
    fun thePosition_belongsToTheLineThatStartedLast() {
        val lines = listOf(line(1_000, "하나"), line(2_000, "둘"))

        assertEquals(listOf(-1, 0, 0, 1, 1), listOf(0L, 1_000L, 1_999L, 2_000L, 90_000L).map(lines::indexAt))
        assertEquals(-1, emptyList<SubtitleLine>().indexAt(5_000))
    }
}
