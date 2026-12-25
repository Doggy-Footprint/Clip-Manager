package com.doggy.clip_manager.core.data.metadata

import com.doggy.clip_manager.core.data.repository.FileInfoRepository
import com.doggy.clip_manager.core.database.ClipDatabase
import com.doggy.clip_manager.core.database.model.FileIdentityEntity
import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.FileStamp
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.VoteSide
import com.doggy.clip_manager.core.model.VoteStep
import com.doggy.clip_manager.core.model.Votes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FileInfoRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var db: ClipDatabase
    private lateinit var info: FileInfoRepository
    private lateinit var queries: QueryCounter

    @Before
    fun setUp() {
        queries = QueryCounter()
        db = queries.database
        info = db.fileInfoRepository()
    }

    @After
    fun tearDown() = db.close()

    private suspend fun known(vararg pathsAndFingerprints: Pair<String, String>) =
        db.metadataTransactionDao().record(pathsAndFingerprints.map { (path, fp) -> FileIdentityEntity(path, fp, 1, 1) }) { true }

    private suspend fun of(fingerprint: String): FileInfo = info.observe(fingerprint).first()

    @Test
    fun observeByPath_givesEveryPathAllThatIsStoredForItsContent() = runTest {
        known("/a.mp4" to "fpA", "/copy of a.mp4" to "fpA", "/plain.mp4" to "fpPlain")
        val tag = db.tagRepository().create(MediaKind.VIDEO, named("travel"))
        val actor = db.actorRepository().create(named("Kim"))
        db.tagRepository().attach(listOf("fpA"), listOf(tag.id))
        db.actorRepository().attach(listOf("fpA"), listOf(actor.id))
        val group = db.mergeGroupRepository().setGroup(MediaKind.VIDEO, listOf("fpA", "fpElsewhere"))
        info.setFavorite(listOf("fpA"), MediaKind.VIDEO, true)
        info.setAlias("fpA", "Holiday")
        info.setCover("fpA", "/covers/a.gif")
        info.vote(listOf("fpA"), VoteSide.LIKE, VoteStep.PLUS_TEN)
        info.vote(listOf("fpA"), VoteSide.DISLIKE, VoteStep.PLUS_ONE)

        val full = FileInfo("fpA", true, "Holiday", Votes(10, 1), listOf(tag), listOf(actor), "/covers/a.gif", group)
        assertEquals(
            mapOf("/a.mp4" to full, "/copy of a.mp4" to full, "/plain.mp4" to FileInfo("fpPlain")),
            info.observeByPath().first(),
        )
        assertEquals(full, of("fpA"))
    }

    @Test
    fun observeByPath_listsStarredTagsFirstThenByName() = runTest {
        known("/a.mp4" to "fpA")
        val tags = db.tagRepository()
        val ids = listOf("c", "B", "a").map { tags.create(MediaKind.VIDEO, named(it)).id }
        tags.attach(listOf("fpA"), ids)
        tags.setStarred(ids.first(), true)

        assertEquals(listOf("c", "a", "B"), info.observeByPath().first().getValue("/a.mp4").tags.map { it.name })
    }

    @Test
    fun observeByPath_readsManyFilesWithTheSameNumberOfQueriesAsOne() = runTest {
        suspend fun selects() = queries.during { info.observeByPath().first() }
        known("/0.mp4" to "fp0")
        val tag = db.tagRepository().create(MediaKind.VIDEO, named("t"))
        val forOne = selects()
        val many = (0 until 500).map { "/$it.mp4" to "fp$it" }.toTypedArray()
        known(*many)
        db.tagRepository().attach(many.map { it.second }, listOf(tag.id))

        assertTrue("queries for one file: $forOne", forOne > 0)
        assertEquals(forOne, selects())
        assertEquals(500, info.observeByPath().first().values.count { it.tags.size == 1 })
    }

    @Test
    fun reconcile_makesAFileMovedByAnotherAppShowItsInformationAtTheNewPath() = runTest {
        val before = File(tmp.root, "before.mp4").writeAndStamp(patternBytes(80_000), 1_700_000_000_000L)
        val fingerprint = checkNotNull(db.identityRepository().resolve(before.path))
        info.setAlias(fingerprint, "Holiday")
        val after = File(tmp.root, "after.mp4")
        assertTrue(before.renameTo(after))

        info.reconcile(listOf(FileStamp(after.path, after.length(), after.lastModified())))

        assertEquals(mapOf(after.path to "Holiday"), info.observeByPath().first().mapValues { it.value.alias })
    }

    @Test
    fun setFavorite_setsAndClearsEveryGivenFileWhateverItWasBefore() = runTest {
        info.setFavorite(listOf("fp1"), MediaKind.IMAGE, true)

        info.setFavorite(listOf("fp1", "fp2", "fp3"), MediaKind.IMAGE, true)
        assertEquals(listOf(true, true, true), listOf("fp1", "fp2", "fp3").map { of(it).favorite })

        info.setFavorite(listOf("fp1", "fp3", "fp4"), MediaKind.IMAGE, false)
        assertEquals(listOf(false, true, false), listOf("fp1", "fp2", "fp3").map { of(it).favorite })
    }

    @Test
    fun favoriteFolders_areAddedOnceAndRemoved() = runTest {
        info.setFavoriteFolder("/v", true)
        info.setFavoriteFolder("/v", true)
        info.setFavoriteFolder("/w", true)
        assertEquals(setOf("/v", "/w"), info.observeFavoriteFolders().first())

        info.setFavoriteFolder("/v", false)

        assertEquals(setOf("/w"), info.observeFavoriteFolders().first())
    }

    @Test
    fun vote_addsTheSignedStepToOneSideOfEveryGivenFile() = runTest {
        info.vote(listOf("fp1", "fp2"), VoteSide.LIKE, VoteStep.PLUS_TEN)
        info.vote(listOf("fp1"), VoteSide.LIKE, VoteStep.MINUS_ONE)
        info.vote(listOf("fp1"), VoteSide.DISLIKE, VoteStep.PLUS_ONE)

        assertEquals(Votes(likes = 9, dislikes = 1), of("fp1").votes)
        assertEquals(Votes(likes = 10, dislikes = 0), of("fp2").votes)
    }

    @Test
    fun vote_neverGoesBelowZero() = runTest {
        info.vote(listOf("fp1"), VoteSide.DISLIKE, VoteStep.PLUS_ONE)

        info.vote(listOf("fp1"), VoteSide.DISLIKE, VoteStep.MINUS_TEN)
        info.vote(listOf("fp1"), VoteSide.LIKE, VoteStep.PLUS_ONE)

        assertEquals(Votes(likes = 1, dislikes = 0), of("fp1").votes)
    }

    @Test
    fun setAlias_blankNameRemovesIt() = runTest {
        info.setAlias("fp1", "First")
        info.setAlias("fp1", "Second")
        assertEquals("Second", of("fp1").alias)

        info.setAlias("fp1", "  ")

        assertEquals(null, of("fp1").alias)
    }

    @Test
    fun setCover_nullRemovesIt() = runTest {
        info.setCover("fp1", "/covers/1.png")
        info.setCover("fp1", "/covers/2.png")
        assertEquals("/covers/2.png", of("fp1").coverPath)

        info.setCover("fp1", null)

        assertEquals(null, of("fp1").coverPath)
    }

    @Test
    fun renameBookmark_setsTheNameAndAnEmptyOneClearsIt() = runTest {
        val bookmarks = db.metadataRepository()
        val id = bookmarks.addBookmark("fp1", MediaKind.VIDEO, 5_000)
        assertEquals(listOf<String?>(null), bookmarks.observeBookmarks("fp1").first().map { it.name })

        info.renameBookmark(id, "Chorus")
        assertEquals(listOf<String?>("Chorus"), bookmarks.observeBookmarks("fp1").first().map { it.name })

        info.renameBookmark(id, " ")
        assertEquals(listOf<String?>(null), bookmarks.observeBookmarks("fp1").first().map { it.name })
    }

    @Test
    fun copyTo_carriesFavoriteTagsActorsAndNamedBookmarksButNothingElse() = runTest {
        val tag = db.tagRepository().create(MediaKind.VIDEO, named("travel"))
        val actor = db.actorRepository().create(named("Kim"))
        db.tagRepository().attach(listOf("src"), listOf(tag.id))
        db.actorRepository().attach(listOf("src"), listOf(actor.id))
        db.mergeGroupRepository().setGroup(MediaKind.VIDEO, listOf("src", "next"))
        info.setFavorite(listOf("src"), MediaKind.VIDEO, true)
        info.setAlias("src", "Holiday")
        info.setCover("src", "/covers/a.gif")
        info.vote(listOf("src"), VoteSide.LIKE, VoteStep.PLUS_ONE)
        val metadata = db.metadataRepository()
        info.renameBookmark(metadata.addBookmark("src", MediaKind.VIDEO, 5_000), "Chorus")
        metadata.addBookmark("src", MediaKind.VIDEO, 60_000)
        val source = of("src")

        metadata.copyTo("src", "dst") { if (it < 10_000) it - 1_000 else null }

        assertEquals(FileInfo("dst", favorite = true, tags = listOf(tag), actors = listOf(actor)), of("dst"))
        assertEquals(listOf(4_000L to "Chorus"), metadata.observeBookmarks("dst").first().map { it.position to it.name })
        assertEquals(source, of("src"))
        assertFalse(source == of("dst"))
    }
}
