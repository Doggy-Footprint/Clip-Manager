package com.doggy.clip_manager.core.testing.repository

import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.LabelName
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.TagGender
import com.doggy.clip_manager.core.model.VoteSide
import com.doggy.clip_manager.core.model.VoteStep
import com.doggy.clip_manager.core.model.Votes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TestMetadataStoreTest {
    private val store = TestMetadataStore()
    private val identities = TestMediaIdentityRepository(mapOf("/v/a.mp4" to "fpA", "/v/copy.mp4" to "fpA", "/w/b.mp4" to "fpB"), store)
    private val metadata = TestMediaMetadataRepository(store)
    private val info = TestFileInfoRepository(store)
    private val tags = TestTagRepository(store)
    private val actors = TestActorRepository(store)
    private val groups = TestMergeGroupRepository(store)

    private fun named(text: String) = checkNotNull(LabelName.parse(text))

    @Test
    fun writesThroughOneFake_showInTheFileMapOfAnother() = runTest {
        val tag = tags.create(MediaKind.VIDEO, named("travel"), TagGender.FEMALE)
        val actor = actors.create(named("Kim"))
        tags.attach(listOf("fpA"), listOf(tag.id, 999))
        actors.attach(listOf("fpA"), listOf(actor.id))
        metadata.toggleFavorite("fpA", MediaKind.VIDEO)
        info.setAlias("fpA", "Holiday")
        info.setCover("fpA", "/v/cover.png")
        info.vote(listOf("fpA"), VoteSide.LIKE, VoteStep.PLUS_TEN)
        info.vote(listOf("fpA"), VoteSide.LIKE, VoteStep.MINUS_ONE)
        val group = groups.setGroup(MediaKind.VIDEO, listOf("fpB", "fpA"))

        val full = FileInfo("fpA", true, "Holiday", Votes(likes = 9), listOf(tag), listOf(actor), "/v/cover.png", group)
        assertEquals(mapOf("/v/a.mp4" to full, "/v/copy.mp4" to full, "/w/b.mp4" to FileInfo("fpB", groupId = group)), info.observeByPath().first())
        assertEquals(TagGender.NONE, tag.gender)
    }

    @Test
    fun folderMove_movesEveryPathBelowIt() = runTest {
        info.setFavoriteFolder("/v", true)

        identities.onMoved("/v", "/moved")

        assertEquals(setOf("/moved/a.mp4", "/moved/copy.mp4", "/w/b.mp4"), info.observeByPath().first().keys)
        assertEquals(setOf("/moved"), info.observeFavoriteFolders().first())
    }

    @Test
    fun pathsThatAreGone_loseTheirFileButTheLabelsStayWithTheContent() = runTest {
        metadata.toggleFavorite("fpA", MediaKind.VIDEO)
        identities.setFingerprint("/v 2/c.mp4", "fpC")

        identities.onGone(listOf("/v", "/w/b.mp4"))
        assertEquals(setOf("/v 2/c.mp4"), info.observeByPath().first().keys)

        identities.setFingerprint("/restored/a.mp4", "fpA")
        assertEquals(true, info.observeByPath().first().getValue("/restored/a.mp4").favorite)
    }

    @Test
    fun renameToANameInUse_mergesTagsAndActors() = runTest {
        val typo = tags.create(MediaKind.VIDEO, named("trvel"))
        val right = tags.create(MediaKind.VIDEO, named("travel"))
        tags.setStarred(right.id, true)
        tags.attach(listOf("fpA"), listOf(typo.id))
        tags.attach(listOf("fpA", "fpB"), listOf(right.id))
        val kmi = actors.create(named("Kmi"))
        actors.attach(listOf("fpA"), listOf(actors.create(named("Kim")).id))

        tags.rename(typo.id, named("Travel"))
        actors.rename(kmi.id, named("Kim"))

        assertEquals(listOf(Triple("Travel", true, 2)), tags.observeTags(MediaKind.VIDEO).first().map { Triple(it.tag.name, it.tag.starred, it.useCount) })
        assertEquals(listOf("Kim" to 1), actors.observeActors().first().map { it.actor.name to it.useCount })
    }

    @Test
    fun setGroup_takesFilesOutOfTheirOldGroup() = runTest {
        groups.setGroup(MediaKind.VIDEO, listOf("a", "b", "c"))
        val pair = groups.setGroup(MediaKind.VIDEO, listOf("d", "e"))

        groups.setGroup(MediaKind.VIDEO, listOf("d", "a"))
        assertEquals(listOf(listOf("b", "c"), listOf("d", "a")), groups.observeGroups().first().map { it.fingerprints })
        assertNull(groups.setGroup(MediaKind.VIDEO, listOf("a"), replacing = pair))

        assertEquals(listOf(listOf("b", "c")), groups.observeGroups().first().map { it.fingerprints })
    }

    @Test
    fun copyTo_carriesFavoriteTagsActorsAndNamedBookmarksButNothingElse() = runTest {
        val tag = tags.create(MediaKind.VIDEO, named("travel"))
        tags.attach(listOf("fpA"), listOf(tag.id))
        info.setFavorite(listOf("fpA"), MediaKind.VIDEO, true)
        info.setAlias("fpA", "Holiday")
        info.renameBookmark(metadata.addBookmark("fpA", MediaKind.VIDEO, 5_000), "Chorus")
        metadata.addBookmark("fpA", MediaKind.VIDEO, 60_000)

        metadata.copyTo("fpA", "edited") { if (it < 10_000) it - 1_000 else null }

        assertEquals(FileInfo("edited", favorite = true, tags = listOf(tag)), info.observe("edited").first())
        assertEquals(listOf(4_000L to "Chorus"), metadata.observeBookmarks("edited").first().map { it.position to it.name })
    }
}
