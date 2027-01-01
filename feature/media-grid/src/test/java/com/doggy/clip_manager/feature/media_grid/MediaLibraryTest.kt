package com.doggy.clip_manager.feature.media_grid

import com.doggy.clip_manager.core.model.Actor
import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MergeGroup
import com.doggy.clip_manager.core.model.Tag
import com.doggy.clip_manager.core.model.Votes
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaLibraryTest {
    private val travel = tag(1, "여행_2024")
    private val night = tag(2, "Night View")
    private val rough = tag(3, "편집 전")
    private val kim = Actor(1, "Kim Hana")
    private val lee = Actor(2, "이서준")

    private val beach = mediaEntry("beach_10.mp4", modifiedSeconds = 30, sizeBytes = 500, lengthMs = 9_000)
    private val city = mediaEntry("City 2.mp4", modifiedSeconds = 10, sizeBytes = 900, lengthMs = 60_000)
    private val dawn = mediaEntry("dawn.mp4", modifiedSeconds = 20, sizeBytes = 100, lengthMs = null)

    private fun library(
        vararg described: Pair<MediaEntry, FileInfo?>,
        groups: List<MergeGroup> = emptyList(),
    ) = MediaLibrary(
        entries = described.map { it.first },
        infoByPath = described.mapNotNull { (entry, info) -> info?.let { checkNotNull(entry.filePath) to it } }.toMap(),
        groups = groups,
    )

    private fun info(
        fingerprint: String,
        tags: List<Tag> = emptyList(),
        actors: List<Actor> = emptyList(),
        alias: String? = null,
        likes: Int = 0,
        dislikes: Int = 0,
        favorite: Boolean = false,
    ) = FileInfo(fingerprint, favorite = favorite, alias = alias, votes = Votes(likes, dislikes), tags = tags, actors = actors)

    private fun List<MediaCard>.names() = map { it.name }

    private fun GridFilter.shownFrom(library: MediaLibrary) = library.cards(GridQuery(filter = this)).names().toSet()

    private val described = library(
        beach to info("b", tags = listOf(travel, night), actors = listOf(kim)),
        city to info("c", tags = listOf(night), actors = listOf(lee), alias = "서울 야경"),
        dawn to null,
    )

    @Test
    fun search_needsEveryWordAndLooksInNameAliasTagsAndActors() {
        fun search(text: String) = GridFilter(search = text).shownFrom(described)

        assertEquals(setOf("beach_10.mp4"), search("BEACH"))
        assertEquals(setOf("서울 야경"), search("야경"))
        assertEquals(setOf("서울 야경"), search("city"))
        assertEquals(setOf("beach_10.mp4", "서울 야경"), search("night_view"))
        assertEquals(setOf("beach_10.mp4"), search("  hana　여행 "))
        assertEquals(setOf("beach_10.mp4"), search("beach 10"))
        assertEquals(emptySet<String>(), search("hana 서울"))
        assertEquals(setOf("beach_10.mp4", "서울 야경", "dawn.mp4"), search("  "))
    }

    @Test
    fun includedTags_mustAllBeOnTheFile() {
        assertEquals(setOf("beach_10.mp4", "서울 야경"), GridFilter(tagRules = mapOf(2L to LabelRule.INCLUDE)).shownFrom(described))
        assertEquals(
            setOf("beach_10.mp4"),
            GridFilter(tagRules = mapOf(1L to LabelRule.INCLUDE, 2L to LabelRule.INCLUDE)).shownFrom(described),
        )
    }

    @Test
    fun anyOfTags_needOneOfThemOnTopOfTheIncludedOnes() {
        val library = library(
            beach to info("b", tags = listOf(travel, night)),
            city to info("c", tags = listOf(night, rough)),
            dawn to info("d", tags = listOf(night)),
        )
        val oneOf = mapOf(1L to LabelRule.ANY_OF, 3L to LabelRule.ANY_OF)

        assertEquals(setOf("beach_10.mp4", "City 2.mp4"), GridFilter(tagRules = oneOf).shownFrom(library))
        assertEquals(setOf("beach_10.mp4", "City 2.mp4"), GridFilter(tagRules = oneOf + (2L to LabelRule.INCLUDE)).shownFrom(library))
        assertEquals(setOf("City 2.mp4"), GridFilter(tagRules = mapOf(3L to LabelRule.ANY_OF, 1L to LabelRule.EXCLUDE)).shownFrom(library))
    }

    @Test
    fun excludedTagsAndActors_hideTheFilesThatHaveThem() {
        assertEquals(setOf("서울 야경", "dawn.mp4"), GridFilter(tagRules = mapOf(1L to LabelRule.EXCLUDE)).shownFrom(described))
        assertEquals(setOf("beach_10.mp4", "dawn.mp4"), GridFilter(actorRules = mapOf(2L to LabelRule.EXCLUDE)).shownFrom(described))
        assertEquals(setOf("beach_10.mp4"), GridFilter(actorRules = mapOf(1L to LabelRule.INCLUDE)).shownFrom(described))
    }

    @Test
    fun untaggedOnly_keepsFilesWithoutATagEvenWhenTheyHaveAnActor() {
        val library = library(
            beach to info("b", tags = listOf(travel)),
            city to info("c", actors = listOf(lee)),
            dawn to null,
        )

        assertEquals(setOf("City 2.mp4", "dawn.mp4"), GridFilter(untaggedOnly = true).shownFrom(library))
    }

    @Test
    fun tagsOfAnotherKind_doNotCountForTheTab() {
        val imageTag = tag(9, "사진", kind = MediaKind.IMAGE)
        val library = library(beach to info("b", tags = listOf(imageTag)))

        assertEquals(emptyList<Tag>(), library.cards(GridQuery()).single().tags)
        assertEquals(setOf("beach_10.mp4"), GridFilter(untaggedOnly = true).shownFrom(library))
    }

    @Test
    fun sort_ordersByEachKeyInBothDirections() {
        val library = library(beach to info("b", likes = 1, dislikes = 5), city to info("c", likes = 2), dawn to null)
        fun order(key: GridSort, descending: Boolean) = library.cards(GridQuery(sort = SortOrder(key, descending))).names()

        val expected = mapOf(
            GridSort.VOTES to listOf("City 2.mp4", "dawn.mp4", "beach_10.mp4"),
            GridSort.NAME to listOf("dawn.mp4", "City 2.mp4", "beach_10.mp4"),
            GridSort.MODIFIED to listOf("beach_10.mp4", "dawn.mp4", "City 2.mp4"),
            GridSort.SIZE to listOf("City 2.mp4", "beach_10.mp4", "dawn.mp4"),
            GridSort.LENGTH to listOf("City 2.mp4", "beach_10.mp4", "dawn.mp4"),
        )
        assertEquals(expected, expected.keys.associateWith { order(it, descending = true) })
        assertEquals(expected.mapValues { it.value.reversed() }, expected.keys.associateWith { order(it, descending = false) })
    }

    @Test
    fun playedSort_startsFromTheOrderOfNamesUntilThePlaybacksAreKnown() {
        val library = library(dawn to null, beach to null, city to null)

        val orders = listOf(true, false).map { library.cards(GridQuery(sort = SortOrder(GridSort.PLAYED, it))).names() }

        assertEquals(List(2) { listOf("beach_10.mp4", "City 2.mp4", "dawn.mp4") }, orders)
    }

    @Test
    fun nameSort_comparesNumbersByValueAndUsesTheAlias() {
        val two = mediaEntry("clip 2.mp4")
        val ten = mediaEntry("clip 10.mp4")
        val renamed = mediaEntry("zzz.mp4")
        val library = library(ten to null, renamed to info("z", alias = "clip 3"), two to null)

        assertEquals(listOf("clip 2.mp4", "clip 3", "clip 10.mp4"), library.cards(GridQuery()).names())
    }

    @Test
    fun equalScores_stayInNameOrderWhateverTheDirection() {
        val library = library(dawn to null, beach to null, city to null)
        val byName = listOf("beach_10.mp4", "City 2.mp4", "dawn.mp4")

        assertEquals(byName, library.cards(GridQuery(sort = SortOrder(GridSort.VOTES, descending = true))).names())
        assertEquals(byName, library.cards(GridQuery(sort = SortOrder(GridSort.VOTES, descending = false))).names())
    }

    @Test
    fun chosenFolders_showTheirFilesAndThoseBelowThem() {
        val inside = mediaEntry("a.mp4", path = "/storage/emulated/0/Movies/a.mp4")
        val below = mediaEntry("b.mp4", path = "/storage/emulated/0/Movies/trip/b.mp4")
        val sibling = mediaEntry("c.mp4", path = "/storage/emulated/0/Movies 2/c.mp4")
        val card = mediaEntry("d.mp4", path = "/storage/ABCD-1234/DCIM/d.mp4")
        val pathless = mediaEntry("e.mp4", path = null)
        val library = library(inside to null, below to null, sibling to null, card to null, pathless to null)

        assertEquals(listOf("a.mp4", "b.mp4", "c.mp4", "d.mp4", "e.mp4"), library.cards(GridQuery()).names())
        assertEquals(listOf("a.mp4", "b.mp4"), library.cards(GridQuery(folders = setOf("/storage/emulated/0/Movies"))).names())
        assertEquals(
            listOf("b.mp4", "d.mp4"),
            library.cards(GridQuery(folders = setOf("/storage/emulated/0/Movies/trip", "/storage/ABCD-1234"))).names(),
        )
    }

    @Test
    fun mergedFiles_showAsOneCardInTheirMergedOrder() {
        val library = library(
            beach to info("b", tags = listOf(travel, night), actors = listOf(kim), likes = 3, favorite = true),
            city to info("c", tags = listOf(night, rough), actors = listOf(lee), likes = 1),
            dawn to info("d"),
            groups = listOf(MergeGroup(7, MediaKind.VIDEO, listOf("c", "b"))),
        )

        val (merged, alone) = library.cards(GridQuery())

        assertEquals("City 2.mp4", merged.name)
        assertEquals(listOf(city, beach), merged.files.map { it.entry })
        assertEquals(1, merged.otherFiles)
        assertEquals(1_400L, merged.sizeBytes)
        assertEquals(69_000L, merged.lengthMs)
        assertEquals(30L, merged.modifiedSeconds)
        assertEquals(4, merged.score)
        assertEquals(listOf(night, rough, travel), merged.tags)
        assertEquals(listOf(lee, kim), merged.actors)
        assertEquals(false, merged.favorite)
        assertEquals(listOf(dawn), alone.files.map { it.entry })
    }

    @Test
    fun mergedCard_isFoundByWhatAnyOfItsFilesHas() {
        val library = library(
            beach to info("b", tags = listOf(travel)),
            city to info("c", tags = listOf(rough)),
            groups = listOf(MergeGroup(7, MediaKind.VIDEO, listOf("c", "b"))),
        )

        assertEquals(setOf("City 2.mp4"), GridFilter(search = "beach").shownFrom(library))
        assertEquals(setOf("City 2.mp4"), GridFilter(tagRules = mapOf(1L to LabelRule.INCLUDE, 3L to LabelRule.INCLUDE)).shownFrom(library))
        assertEquals(emptySet<String>(), GridFilter(tagRules = mapOf(1L to LabelRule.EXCLUDE)).shownFrom(library))
    }

    @Test
    fun groupMembersThatAreGone_leaveTheGroupAndALoneMemberShowsNormally() {
        val threeOfWhichOneIsGone = MergeGroup(7, MediaKind.VIDEO, listOf("b", "gone", "c"))
        val twoOfWhichOneIsGone = MergeGroup(8, MediaKind.VIDEO, listOf("gone too", "d"))
        val library = library(
            beach to info("b"),
            city to info("c"),
            dawn to info("d"),
            groups = listOf(threeOfWhichOneIsGone, twoOfWhichOneIsGone),
        )

        val cards = library.cards(GridQuery())

        assertEquals(listOf(listOf(beach, city), listOf(dawn)), cards.map { card -> card.files.map { it.entry } })
    }

    @Test
    fun copyOfAMergedFile_keepsItsOwnCard() {
        val copy = mediaEntry("beach copy.mp4")
        val library = library(
            beach to info("b"),
            copy to info("b"),
            city to info("c"),
            groups = listOf(MergeGroup(7, MediaKind.VIDEO, listOf("b", "c"))),
        )

        val cards = library.cards(GridQuery())

        assertEquals(setOf(listOf(beach, city), listOf(copy)), cards.map { card -> card.files.map { it.entry } }.toSet())
    }

    @Test
    fun tenThousandFiles_areAllListedOnceAndNarrowed() {
        val entries = (1..10_000).map { mediaEntry("clip $it.mp4", sizeBytes = it.toLong()) }
        val library = library(
            *entries.mapIndexed { index, entry -> entry to info("f$index", tags = if (index % 100 == 0) listOf(travel) else listOf(night)) }.toTypedArray(),
            groups = (0 until 1_000 step 2).map { MergeGroup(it.toLong(), MediaKind.VIDEO, listOf("f$it", "f${it + 1}")) },
        )

        val all = library.cards(GridQuery(sort = SortOrder(GridSort.SIZE, descending = true)))
        val narrowed = library.cards(GridQuery(GridFilter(search = "clip 90", tagRules = mapOf(1L to LabelRule.INCLUDE))))

        assertEquals(9_500, all.size)
        assertEquals(10_000, all.sumOf { it.files.size })
        assertEquals("clip 10000.mp4", all.first().name)
        assertEquals((1..10_000 step 100).filter { "90" in "$it" }.map { "clip $it.mp4" }, narrowed.names())
    }
}
