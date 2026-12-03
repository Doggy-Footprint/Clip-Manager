package com.doggy.clip_manager.feature.documentviewer.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextFindTest {
    private val lines = listOf("Error at start", "nothing", "error error", "", "ERROR")

    @Test
    fun matchesAreFoundCaseInsensitivelyWithTheirPositions() {
        val found = findInLines(lines, "error")
        assertEquals(
            listOf(TextMatch(0, 0, 5), TextMatch(2, 0, 5), TextMatch(2, 6, 11), TextMatch(4, 0, 5)),
            found.matches,
        )
        assertFalse(found.truncated)
    }

    @Test
    fun matchesDoNotOverlap() {
        assertEquals(listOf(TextMatch(0, 0, 2), TextMatch(0, 2, 4)), findInLines(listOf("aaaaa"), "aa").matches)
    }

    @Test
    fun searchStopsAtTheLimitAndSaysSo() {
        val found = findInLines(lines, "error", limit = 2)
        assertEquals(2, found.matches.size)
        assertTrue(found.truncated)
    }

    @Test
    fun matchesOnALine_areThatLinesMatchesOnly() {
        val matches = findInLines(lines, "error").matches
        assertEquals(listOf(TextMatch(2, 0, 5), TextMatch(2, 6, 11)), matches.onLine(2))
        assertEquals(emptyList<TextMatch>(), matches.onLine(1))
        assertEquals(listOf(TextMatch(4, 0, 5)), matches.onLine(4))
    }

    @Test
    fun nextAndPreviousWrapAround() {
        assertEquals(1, stepMatch(0, 3, 1))
        assertEquals(0, stepMatch(2, 3, 1))
        assertEquals(2, stepMatch(0, 3, -1))
    }

    @Test
    fun theFirstMatchShownIsTheNearestFromTheVisibleLine() {
        val matches = findInLines(lines, "error").matches
        assertEquals(1, matches.nearestFrom(1))
        assertEquals(3, matches.nearestFrom(3))
        assertEquals(0, matches.nearestFrom(5))
    }

    @Test
    fun findState_stepsThroughMatchesAndWraps() {
        val find = TextFind()
        find.show(findInLines(lines, "error"), fromLine = 3)
        assertEquals(TextMatch(4, 0, 5), find.currentMatch)
        find.step(1)
        assertEquals(TextMatch(0, 0, 5), find.currentMatch)
        find.step(-1)
        assertEquals(TextMatch(4, 0, 5), find.currentMatch)
    }
}
