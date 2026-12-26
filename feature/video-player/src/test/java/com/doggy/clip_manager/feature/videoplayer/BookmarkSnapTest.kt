package com.doggy.clip_manager.feature.videoplayer

import org.junit.Assert.assertEquals
import org.junit.Test

class BookmarkSnapTest {
    private val hour = SeekScale(durationMs = 3_600_000, trackWidthPx = 1_000)
    private val minute = SeekScale(durationMs = 60_000, trackWidthPx = 1_000)
    private val bookmarks = listOf(20_000L, 30_000L)

    @Test
    fun releasedWithinReach_landsOnTheBookmark() {
        assertEquals(20_000L, snapToBookmark(20_600, bookmarks, minute, reachPx = 12f))
        assertEquals(20_000L, snapToBookmark(19_400, bookmarks, minute, reachPx = 12f))
    }

    @Test
    fun releasedOutOfReach_staysWhereItWasReleased() {
        assertEquals(20_800L, snapToBookmark(20_800, bookmarks, minute, reachPx = 12f))
        assertEquals(5_000L, snapToBookmark(5_000, emptyList(), minute, reachPx = 12f))
    }

    @Test
    fun reachIsMeasuredInPixels_soTheSameTimeGapSnapsOnlyInALongVideo() {
        assertEquals(30_000L, snapToBookmark(60_000, bookmarks, hour, reachPx = 12f))
        assertEquals(60_000L, snapToBookmark(60_000, bookmarks, minute, reachPx = 12f))
    }

    @Test
    fun betweenTwoBookmarks_theNearerOneWins() {
        assertEquals(30_000L, snapToBookmark(26_000, bookmarks, hour, reachPx = 12f))
    }

    @Test
    fun aVideoOfUnknownLength_neverSnaps() {
        assertEquals(20_001L, snapToBookmark(20_001, bookmarks, SeekScale(0, 1_000), reachPx = 12f))
    }
}
