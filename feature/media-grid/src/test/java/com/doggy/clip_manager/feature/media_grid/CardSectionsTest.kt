package com.doggy.clip_manager.feature.media_grid

import com.doggy.clip_manager.core.model.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class CardSectionsTest {
    private val seoul = ZoneId.of("Asia/Seoul")

    private fun photo(name: String, year: Int, month: Int, day: Int) = MediaCard(
        mediaEntry(name, MediaKind.IMAGE, modifiedSeconds = LocalDateTime.of(year, month, day, 0, 30).atZone(seoul).toEpochSecond()),
    )

    private val undated = MediaCard(mediaEntry("undated.jpg", MediaKind.IMAGE))

    @Test
    fun eachMonth_startsASection_inTheTimeZoneOfTheUser() {
        val cards = listOf(photo("a.jpg", 2026, 12, 31), photo("b.jpg", 2026, 12, 1), photo("c.jpg", 2026, 11, 30), photo("d.jpg", 2025, 12, 5), undated)

        val expected = listOf(
            CardSection(YearMonth.of(2026, 12), 0),
            CardSection(YearMonth.of(2026, 11), 2),
            CardSection(YearMonth.of(2025, 12), 3),
            CardSection(null, 4),
        )
        assertEquals(expected, cards.monthSections(seoul))
        assertEquals(emptyList<CardSection>(), emptyList<MediaCard>().monthSections(seoul))
    }

    @Test
    fun itemOfACard_countsTheHeadersAboveIt() {
        val sections = listOf(CardSection(YearMonth.of(2026, 12), 0), CardSection(YearMonth.of(2026, 11), 2))

        assertEquals(listOf(1, 2, 4, 5), (0..3).map(sections::itemOf))
        assertEquals(listOf(0, 1, 2), (0..2).map(emptyList<CardSection>()::itemOf))
    }

    @Test
    fun undatedFiles_endTheListInBothDirections() {
        val library = MediaLibrary(listOf(undated, photo("old.jpg", 2024, 1, 1), photo("new.jpg", 2026, 1, 1)).map { it.entry })
        fun order(descending: Boolean) = library.arranged(emptySet(), SortOrder(GridSort.MODIFIED, descending)).map { it.name }

        assertEquals(listOf("new.jpg", "old.jpg", "undated.jpg"), order(descending = true))
        assertEquals(listOf("old.jpg", "new.jpg", "undated.jpg"), order(descending = false))
    }

    @Test
    fun twentyThousandImages_keepEveryCardInASection() {
        val cards = List(20_000) { MediaCard(mediaEntry("$it.jpg", MediaKind.IMAGE, modifiedSeconds = 1_800_000_000L - it * 7_200L)) }

        val sections = cards.monthSections(seoul)

        assertEquals(sections.map { it.month }.distinct(), sections.map { it.month })
        assertEquals(20_000 + sections.size - 1, sections.itemOf(19_999))
    }
}
