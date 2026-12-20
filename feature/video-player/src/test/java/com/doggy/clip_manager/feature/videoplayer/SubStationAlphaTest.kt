package com.doggy.clip_manager.feature.videoplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubStationAlphaTest {
    private val styles = """
        [Script Info]
        ScriptType: v4.00+

        [V4+ Styles]
        Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
        Style: Default,Arial,20,&H00FFFFFF,&H000000FF,&H00000000,&H00000000,0,0,0,0,100,100,0,0,1,2,2,2,10,10,10,1

    """.trimIndent()

    private fun ass(events: String, name: String = "movie.ass") = parseSubtitleFile(
        name,
        (styles + "\n[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n" + events.trimIndent()).toByteArray(),
    ).single().track

    @Test
    fun centisecondTimes_showTheCueInsideItsInterval() {
        val track = ass(
            """
            Dialogue: 0,0:00:01.00,0:00:02.50,Default,,0,0,0,,first
            Dialogue: 0,1:00:00.25,1:00:01.00,Default,,0,0,0,,an hour in
            """,
        )

        assertNull(track.textAt(999))
        assertEquals("first", track.textAt(1_000))
        assertEquals("first", track.textAt(2_499))
        assertNull(track.textAt(2_500))
        assertNull(track.textAt(3_600_249))
        assertEquals("an hour in", track.textAt(3_600_250))
    }

    @Test
    fun commasInTheText_stayInTheText() {
        val track = ass("Dialogue: 0,0:00:01.00,0:00:02.00,Default,Speaker,0,0,0,,Hello, world, again")

        assertEquals("Hello, world, again", track.textAt(1_500))
    }

    @Test
    fun commentLines_neverShow() {
        val track = ass(
            """
            Comment: 0,0:00:01.00,0:00:09.00,Default,,0,0,0,,translator note
            Dialogue: 0,0:00:01.00,0:00:02.00,Default,,0,0,0,,spoken
            """,
        )

        assertEquals("spoken", track.textAt(1_500))
        assertNull(track.textAt(5_000))
    }

    @Test
    fun overrideBlocksAreStripped_andBreaksBecomeNewlinesAndSpaces() {
        val track = ass(
            """
            Dialogue: 0,0:00:01.00,0:00:02.00,Default,,0,0,0,,{\an8}{\i1}line one{\i0}\Nline two
            Dialogue: 0,0:00:03.00,0:00:04.00,Default,,0,0,0,,soft\nbreak and hard\hspace
            Dialogue: 0,0:00:05.00,0:00:06.00,Default,,0,0,0,,{\pos(320,50)\pbo10}placed
            """,
        )

        assertEquals("line one\nline two", track.textAt(1_500))
        assertEquals("soft\nbreak and hard space", track.textAt(3_500))
        assertEquals("placed", track.textAt(5_500))
    }

    @Test
    fun drawingModeShapes_areDropped() {
        val track = ass(
            """
            Dialogue: 0,0:00:01.00,0:00:02.00,Default,,0,0,0,,{\p1}m 0 0 l 100 0 100 100 0 100{\p0}caption
            Dialogue: 1,0:00:01.00,0:00:09.00,Default,,0,0,0,,{\an7\p2}m 0 0 l 10 0 10 10
            """,
        )

        assertEquals("caption", track.textAt(1_500))
        assertNull(track.textAt(5_000))
    }

    @Test
    fun theEventsFormatLine_decidesTheColumns() {
        val text = styles + "\n[Events]\nFormat: Start, End, Style, Text\nDialogue: 0:00:01.00,0:00:02.00,Default,a, b\n"

        assertEquals("a, b", parseSubtitleFile("movie.ass", text.toByteArray()).single().track.textAt(1_500))
    }

    @Test
    fun anSsaFile_withMarkedColumn_reads() {
        val text = """
            [Script Info]
            ScriptType: v4.00

            [Events]
            Format: Marked, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: Marked=0,0:00:01.00,0:00:02.00,Default,NTP,0000,0000,0000,!Effect,SSA line
        """.trimIndent()

        assertEquals("SSA line", parseSubtitleFile("movie.ssa", text.toByteArray()).single().track.textAt(1_500))
    }
}
