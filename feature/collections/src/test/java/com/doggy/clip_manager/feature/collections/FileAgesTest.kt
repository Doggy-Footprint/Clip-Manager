package com.doggy.clip_manager.feature.collections

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class FileAgesTest {
    private fun at(month: Int, day: Int, hour: Int, minute: Int = 0): Calendar =
        Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"), Locale.KOREA).apply {
            clear()
            set(2026, month - 1, day, hour, minute)
        }

    private fun ageOf(now: Calendar, modified: Calendar): FileAge = FileAges(now).of(modified.timeInMillis)

    @Test
    fun days_changeAtMidnight() {
        val wednesday = at(month = 7, day = 15, hour = 9)

        assertEquals(FileAge.TODAY, ageOf(wednesday, at(7, 15, 0)))
        assertEquals(FileAge.YESTERDAY, ageOf(wednesday, at(7, 14, 23, 59)))
        assertEquals(FileAge.YESTERDAY, ageOf(wednesday, at(7, 14, 0)))
        assertEquals(FileAge.THIS_WEEK, ageOf(wednesday, at(7, 13, 23, 59)))
    }

    @Test
    fun week_beginsOnSunday() {
        val wednesday = at(month = 7, day = 15, hour = 9)

        assertEquals(FileAge.THIS_WEEK, ageOf(wednesday, at(7, 12, 0)))
        assertEquals(FileAge.EARLIER, ageOf(wednesday, at(7, 11, 23, 59)))
    }

    @Test
    fun onSunday_saturdayIsYesterdayAndFridayIsEarlier() {
        val sunday = at(month = 7, day = 12, hour = 9)

        assertEquals(FileAge.YESTERDAY, ageOf(sunday, at(7, 11, 12)))
        assertEquals(FileAge.EARLIER, ageOf(sunday, at(7, 10, 12)))
    }

    @Test
    fun fileFromAClockAheadOfThisOne_countsAsToday() {
        assertEquals(FileAge.TODAY, ageOf(at(month = 7, day = 15, hour = 9), at(8, 1, 0)))
    }
}
