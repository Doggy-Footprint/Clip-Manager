package com.doggy.clip_manager.feature.documentviewer.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageCacheTest {
    private val cache = PageCache<String>(budgetBytes = 10) { it.length.toLong() }

    @Test
    fun overBudget_evictsTheLeastRecentlyUsedPage() {
        cache.put(0, "aaaa")
        cache.put(1, "bbbb")
        cache.put(2, "cccc")
        assertNull(cache[0])
        assertEquals("bbbb", cache[1])
        assertEquals("cccc", cache[2])
        assertEquals(8L, cache.totalBytes)
    }

    @Test
    fun pinnedPages_surviveEvictionEvenOverBudget() {
        cache.pin(0)
        cache.pin(1)
        cache.pin(2)
        cache.put(0, "aaaa")
        cache.put(1, "bbbb")
        cache.put(2, "cccc")
        assertEquals(listOf("aaaa", "bbbb", "cccc"), listOf(cache[0], cache[1], cache[2]))
    }

    @Test
    fun unpinningWhileOverBudget_evictsThePageThatLeft() {
        listOf(0, 1, 2).forEach(cache::pin)
        cache.put(0, "aaaa")
        cache.put(1, "bbbb")
        cache.put(2, "cccc")
        cache.unpin(1)
        assertNull(cache[1])
        assertEquals(8L, cache.totalBytes)
    }

    @Test
    fun pinningAPageAgain_makesItTheMostRecent() {
        cache.put(0, "aaaa")
        cache.put(1, "bbbb")
        cache.pin(0)
        cache.unpin(0)
        cache.put(2, "cccc")
        assertNull(cache[1])
        assertEquals("aaaa", cache[0])
    }

    @Test
    fun replacingAPage_countsOnlyTheNewBitmap() {
        cache.put(0, "aaaa")
        cache.put(0, "bb")
        assertEquals(2L, cache.totalBytes)
    }
}
