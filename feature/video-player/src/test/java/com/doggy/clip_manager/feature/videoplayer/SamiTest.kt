package com.doggy.clip_manager.feature.videoplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.charset.Charset

class SamiTest {
    private val twoLanguages = """
        <SAMI>
        <HEAD>
        <TITLE>movie</TITLE>
        <STYLE TYPE="text/css">
        <!--
        P { margin-left: 8pt; margin-right: 8pt; }
        .KRCC { Name: 한국어 자막; lang: ko-KR; SAMIType: CC; }
        .ENCC { Name: English; lang: en-US; SAMIType: CC; }
        -->
        </STYLE>
        </HEAD>
        <BODY>
        <SYNC Start=1000><P Class=KRCC>똠방각하<br>반갑습니다
        <SYNC Start=1000><P Class=ENCC>Hello<BR>Nice to meet you
        <SYNC Start=3000><P Class=KRCC>&nbsp;
        <SYNC Start=4000><P Class=ENCC>&nbsp;
        <sync start="5000"><p class="krcc"><font color="#ffff00">노란</font> 글자 &amp; 기호
        <SYNC Start=7000><P Class=KRCC>&nbsp;
        </BODY>
        </SAMI>
    """.trimIndent()

    private fun sami(text: String, name: String = "movie.smi") = parseSubtitleFile(name, text.toByteArray(Charset.forName("x-windows-949")))

    @Test
    fun twoClasses_giveTwoTracksKeyedByClassAndLabelledByLanguage() {
        val tracks = sami(twoLanguages)

        assertEquals(listOf("movie.smi#KRCC", "movie.smi#ENCC"), tracks.map { it.key })
        assertEquals(listOf("movie.smi · 한국어", "movie.smi · 영어"), tracks.map { it.label })
    }

    @Test
    fun eachClass_endsAtItsOwnNextSync() {
        val (korean, english) = sami(twoLanguages).map { it.track }

        assertNull(korean.textAt(999))
        assertEquals("똠방각하\n반갑습니다", korean.textAt(1_000))
        assertNull(korean.textAt(3_000))
        assertEquals("Hello\nNice to meet you", english.textAt(3_500))
        assertNull(english.textAt(4_000))
    }

    @Test
    fun lowercaseTagsQuotedAttributesAndInlineMarkup_read() {
        val korean = sami(twoLanguages).first().track

        assertEquals("노란 글자 & 기호", korean.textAt(5_000))
        assertNull(korean.textAt(7_000))
    }

    @Test
    fun numericReferences_areShownAsTheirLetters_andANumericSpaceClearsTheLine() {
        val text = "<SAMI><BODY><SYNC Start=0><P Class=KRCC>It&#39;s &#xAC00;<SYNC Start=2000><P Class=KRCC>&#160;</BODY></SAMI>"

        val track = sami(text).single().track

        assertEquals("It's 가", track.textAt(1_000))
        assertNull(track.textAt(3_000))
    }

    @Test
    fun sourceLineBreaksAreSpaces_andOnlyBrBreaksTheLine() {
        val text = "<SAMI><BODY>\n<SYNC Start=0><P Class=KRCC>첫 줄\r\n이어서<br/>둘째 줄\n<SYNC Start=2000><P Class=KRCC>&nbsp;\n</BODY></SAMI>"

        assertEquals("첫 줄 이어서\n둘째 줄", sami(text).single().track.textAt(1_000))
    }

    @Test
    fun aFileWithoutClasses_givesOneTrackNamedByTheFile() {
        val text = """
            <SAMI><BODY>
            <SYNC Start=500><P>one
            <SYNC Start=1500><P>&nbsp;
            <SYNC Start=2000>two
            </BODY></SAMI>
        """.trimIndent()

        val subtitles = sami(text, name = "movie.sami").single()

        assertEquals("movie.sami", subtitles.key)
        assertEquals("movie.sami", subtitles.label)
        assertEquals("one", subtitles.track.textAt(1_000))
        assertNull(subtitles.track.textAt(1_500))
        assertEquals("two", subtitles.track.textAt(2_000))
        assertEquals("two", subtitles.track.textAt(3_600_000))
    }

    @Test
    fun aClassWithoutLanguage_isLabelledByItsStyleName_orElseByTheClass() {
        val text = """
            <SAMI><HEAD><STYLE TYPE="text/css"><!--
            .DIRCC { Name: Director; SAMIType: CC; }
            --></STYLE></HEAD><BODY>
            <SYNC Start=0><P Class=DIRCC>commentary
            <SYNC Start=0><P Class=XXCC>other
            </BODY></SAMI>
        """.trimIndent()

        assertEquals(listOf("movie.smi · Director", "movie.smi · XXCC"), sami(text).map { it.label })
    }

    @Test
    fun aSyncWithoutAClass_clearsEveryClass() {
        val text = """
            <SAMI><BODY>
            <SYNC Start=0><P Class=KRCC>한국어
            <SYNC Start=0><P Class=ENCC>English
            <SYNC Start=2000>&nbsp;
            </BODY></SAMI>
        """.trimIndent()

        assertEquals(listOf(null, null), sami(text).map { it.track.textAt(2_000) })
        assertEquals(listOf("한국어", "English"), sami(text).map { it.track.textAt(1_000) })
    }
}
