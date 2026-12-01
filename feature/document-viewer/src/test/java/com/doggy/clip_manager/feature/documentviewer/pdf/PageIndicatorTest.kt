package com.doggy.clip_manager.feature.documentviewer.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageIndicatorTest {
    private val pages = listOf(PageSpan(0, 0f, 400f), PageSpan(1, 408f, 808f), PageSpan(2, 816f, 1216f))

    @Test
    fun dominantPage_isThePageCoveringMostOfTheWindow() {
        assertEquals(0, dominantPage(pages, 0f, 470f))
        assertEquals(1, dominantPage(pages, 300f, 770f))
    }

    @Test
    fun dominantPage_atTheEndOfTheDocument_isTheFullyVisibleLastPage() {
        assertEquals(2, dominantPage(pages, 746f, 1216f))
    }

    @Test
    fun dominantPage_tieGoesToTheEarlierPage() {
        assertEquals(0, dominantPage(pages, 204f, 604f))
    }

    @Test
    fun dominantPage_withNoPagesLaidOut_isNull() {
        assertNull(dominantPage(emptyList(), 0f, 470f))
    }

    @Test
    fun parsePageNumber_acceptsOneBasedNumbersWithinTheDocument() {
        assertEquals(2, parsePageNumber("3", 12))
        assertEquals(11, parsePageNumber(" 12 ", 12))
        assertEquals(0, parsePageNumber("1", 1))
    }

    @Test
    fun parsePageNumber_rejectsNumbersOutsideTheDocumentAndNonNumbers() {
        listOf("0", "13", "", "abc", "-1", "2.5").forEach { assertNull(it, parsePageNumber(it, 12)) }
    }
}
