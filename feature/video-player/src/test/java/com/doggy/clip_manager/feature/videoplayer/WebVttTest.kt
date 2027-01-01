package com.doggy.clip_manager.feature.videoplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WebVttTest {
    private fun vtt(text: String) = parseSubtitleFile("movie.vtt", text.toByteArray()).single().track

    @Test
    fun timingsWithAndWithoutHours_showTheCueInsideItsInterval() {
        val track = vtt(
            """
            WEBVTT

            00:01.000 --> 00:02.500
            no hours

            01:00:03.000 --> 01:00:04.000
            with hours
            """.trimIndent(),
        )

        assertNull(track.textAt(999))
        assertEquals("no hours", track.textAt(1_000))
        assertEquals("no hours", track.textAt(2_499))
        assertNull(track.textAt(2_500))
        assertEquals("with hours", track.textAt(3_603_500))
        assertNull(track.textAt(3_604_000))
    }

    @Test
    fun cueIdentifiersAndCueSettings_areNotShown() {
        val track = vtt(
            """
            WEBVTT - with a title

            intro
            00:00:01.000 --> 00:00:02.000 align:start position:10% line:0
            first

            2
            00:00:03.000 --> 00:00:04.000 vertical:rl
            second
            """.trimIndent(),
        )

        assertEquals("first", track.textAt(1_500))
        assertEquals("second", track.textAt(3_500))
    }

    @Test
    fun noteStyleAndRegionBlocks_neverShow() {
        val track = vtt(
            """
            WEBVTT

            STYLE
            ::cue { color: yellow }

            REGION
            id:fred width:40%

            00:00:01.000 --> 00:00:02.000
            kept

            NOTE
            00:00:05.000 --> 00:00:06.000
            a note that looks like a cue
            """.trimIndent(),
        )

        assertEquals("kept", track.textAt(1_500))
        assertNull(track.textAt(5_500))
    }

    @Test
    fun tagsAreStripped_andEntitiesDecoded() {
        val track = vtt(
            """
            WEBVTT

            00:00:01.000 --> 00:00:03.000
            <v Roger Bingham><b>Bold</b> &amp; <i>italic</i> <c.yellow.bg_blue>colour</c></v>
            karaoke <00:00:01.500>tail&nbsp;end &lt;3&gt;
            """.trimIndent(),
        )

        assertEquals("Bold & italic colour\nkaraoke tail end <3>", track.textAt(2_000))
    }

    private fun shown(line: String): String? = vtt("WEBVTT\n\n00:00:01.000 --> 00:00:03.000\n$line\n").textAt(2_000)

    @Test
    fun numericReferences_areShownAsTheirLetters() {
        assertEquals("It's 3 o'clock", shown("It&#39;s 3 o&#x27;clock"))
        assertEquals("가나 가", shown("&#44032;&#45208; &#XAC00;"))
        assertEquals("\uD83D\uDE00", shown("&#x1F600;"))
        assertEquals("<i>", shown("&#60;i&#62;"))
    }

    @Test
    fun aNumberThatIsNoLetter_staysAsWritten() {
        listOf("&#0;", "&#xD83D;", "&#x110000;", "&#99999999999999999999;", "&#;", "&#x;", "&#39").forEach { written ->
            assertEquals("a $written b", shown("a $written b"))
        }
    }

    @Test
    fun aReferenceThatSpellsAnotherReference_isDecodedOnce() {
        assertEquals("&#39;", shown("&amp;#39;"))
    }

    @Test
    fun crLfAndByteOrderMark_readLikePlainText() {
        val text = "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\n첫 줄\n둘째 줄\n"
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + text.replace("\n", "\r\n").toByteArray()

        assertEquals("첫 줄\n둘째 줄", parseSubtitleFile("movie.vtt", bytes).single().track.textAt(1_500))
    }
}
