package com.doggy.clip_manager.feature.media_grid

import com.doggy.clip_manager.core.model.Actor
import com.doggy.clip_manager.core.model.ActorUse
import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.TagUse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class GridFilterTest {
    @Test
    fun choosingTheSameRuleAgain_clearsItAndAnotherRuleReplacesIt() {
        val included = GridFilter().togglingTag(1, LabelRule.INCLUDE)

        assertEquals(mapOf(1L to LabelRule.INCLUDE), included.tagRules)
        assertEquals(GridFilter(), included.togglingTag(1, LabelRule.INCLUDE))
        assertEquals(mapOf(1L to LabelRule.EXCLUDE), included.togglingTag(1, LabelRule.EXCLUDE).tagRules)
        assertEquals(mapOf(1L to LabelRule.INCLUDE), included.togglingActor(1, LabelRule.EXCLUDE).tagRules)
    }

    @Test
    fun untaggedOnlyAndTagRules_replaceEachOther() {
        val tagged = GridFilter(search = "여행").togglingTag(1, LabelRule.INCLUDE).togglingActor(2, LabelRule.EXCLUDE)

        val untagged = tagged.togglingUntagged()

        assertEquals(GridFilter("여행", actorRules = mapOf(2L to LabelRule.EXCLUDE), untaggedOnly = true), untagged)
        assertFalse(untagged.togglingTag(1, LabelRule.ANY_OF).untaggedOnly)
    }

    @Test
    fun search_alsoFindsTheFoldersAFileIsIn() {
        val episode = mediaEntry("S01E07.mp4", path = "/storage/emulated/0/Movies/드라마/푸른 바다/S01E07.mp4")
        val onTheCard = mediaEntry("lesson.mp4", path = "/storage/1A2B-3C4D/강의/lesson.mp4")
        val cards = listOf(episode, onTheCard).toCards()

        assertEquals(listOf("S01E07.mp4"), cards.matching(GridFilter("드라마 07")).map { it.name })
        assertEquals(listOf("lesson.mp4"), cards.matching(GridFilter("강의")).map { it.name })
        assertEquals(emptyList<MediaCard>(), cards.matching(GridFilter("emulated")) + cards.matching(GridFilter("1A2B")))
    }

    @Test
    fun clearingTheRules_keepsTheSearch() {
        val filter = GridFilter("여행", mapOf(1L to LabelRule.INCLUDE), mapOf(2L to LabelRule.EXCLUDE))

        assertEquals(GridFilter("여행"), filter.withoutRules())
    }

    @Test
    fun choosingASortKey_startsInItsUsualDirectionAndFlipsTheSecondTime() {
        val byVotes = SortOrder.startingFor(MediaKind.VIDEO)

        assertEquals(SortOrder(GridSort.VOTES, descending = true), byVotes)
        assertEquals(SortOrder(GridSort.VOTES, descending = false), byVotes.choosing(GridSort.VOTES))
        assertEquals(SortOrder(GridSort.NAME, descending = false), byVotes.choosing(GridSort.NAME))
        assertEquals(SortOrder(GridSort.SIZE, descending = true), byVotes.choosing(GridSort.NAME).choosing(GridSort.SIZE))
        assertEquals(SortOrder(GridSort.NAME, descending = false), SortOrder.startingFor(MediaKind.IMAGE))
        assertEquals(SortOrder(GridSort.NAME, descending = false), SortOrder.startingFor(MediaKind.AUDIO))
        assertEquals(listOf(MediaKind.VIDEO), MediaKind.entries.filter { GridSort.PLAYED in GridSort.offeredFor(it) })
    }

    @Test
    fun choices_countTheCardsOfTheTabAndPutStarredTagsFirst() {
        val rare = tag(1, "가끔", starred = true)
        val common = tag(2, "자주")
        val unused = tag(3, "지운 파일의 태그")
        val actor = Actor(5, "이서준")
        val cards = listOf(
            MediaCard(mediaEntry("a.mp4"), FileInfo("a", tags = listOf(common), actors = listOf(actor))),
            MediaCard(mediaEntry("b.mp4"), FileInfo("b", tags = listOf(rare, common))),
        )

        val choices = labelChoices(cards, listOf(TagUse(unused, 40), TagUse(common, 9), TagUse(rare, 1)), listOf(ActorUse(actor, 30)))

        assertEquals(listOf("가끔" to 1, "자주" to 2, "지운 파일의 태그" to 0), choices.tags.map { it.name to it.cards })
        assertEquals(listOf("이서준" to 1), choices.actors.map { it.name to it.cards })
    }

    @Test
    fun rulesOfDeletedLabels_areDropped() {
        val choices = LabelChoices(tags = listOf(LabelChoice(1, "여행", 1)), actors = listOf(LabelChoice(2, "이서준", 1)))
        val filter = GridFilter("a", mapOf(1L to LabelRule.INCLUDE, 9L to LabelRule.INCLUDE), mapOf(2L to LabelRule.EXCLUDE, 8L to LabelRule.INCLUDE))

        assertEquals(GridFilter("a", mapOf(1L to LabelRule.INCLUDE), mapOf(2L to LabelRule.EXCLUDE)), filter.knownIn(choices))
    }
}
