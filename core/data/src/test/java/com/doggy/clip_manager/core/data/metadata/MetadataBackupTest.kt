package com.doggy.clip_manager.core.data.metadata

import android.database.SQLException
import com.doggy.clip_manager.core.data.backup.MetadataImport
import com.doggy.clip_manager.core.database.ClipDatabase
import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.FileStamp
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.RecentPlayback
import com.doggy.clip_manager.core.model.TagGender
import com.doggy.clip_manager.core.model.VoteSide
import com.doggy.clip_manager.core.model.VoteStep
import com.doggy.clip_manager.core.model.Votes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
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
class MetadataBackupTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var old: ClipDatabase
    private lateinit var new: ClipDatabase
    private lateinit var fingerprint: String

    private val content = patternBytes(80_000, 1)
    private val originalFile get() = File(tmp.root, "original.jpg")

    @Before
    fun setUp() {
        old = newInMemoryDatabase()
        new = newInMemoryDatabase()
    }

    @After
    fun tearDown() {
        old.close()
        new.close()
    }

    private suspend fun ClipDatabase.of(fp: String): FileInfo = fileInfoRepository().observe(fp).first()

    private suspend fun ClipDatabase.bookmarks(fp: String) =
        metadataRepository().observeBookmarks(fp).first().map { it.position to it.name }

    private suspend fun ClipDatabase.groups() = mergeGroupRepository().observeGroups().first().map { it.fingerprints }

    private suspend fun ClipDatabase.import(json: String) = metadataBackup().import(json)

    private suspend fun fill(db: ClipDatabase) {
        originalFile.writeAndStamp(content, 1_700_000_000_000L)
        fingerprint = checkNotNull(db.identityRepository().resolve(originalFile.path))
        val info = db.fileInfoRepository()
        val hat = db.tagRepository().create(MediaKind.IMAGE, named("Red_Hat"), TagGender.FEMALE)
        db.tagRepository().setStarred(hat.id, true)
        db.tagRepository().create(MediaKind.VIDEO, named("unused"))
        db.tagRepository().attach(listOf(fingerprint, "fpNext"), listOf(hat.id))
        db.actorRepository().attach(listOf(fingerprint), listOf(db.actorRepository().create(named("Kim \"K\" 민"))).map { it.id })
        info.setFavorite(listOf(fingerprint), MediaKind.IMAGE, true)
        info.setFavoriteFolder("/pictures", true)
        info.rememberInArchive(FileOperationSource.Archived(originalFile, "inside.jpg"), fingerprint)
        info.setAlias(fingerprint, "Holiday\n1")
        info.setCover(fingerprint, "/covers/1.gif")
        info.vote(listOf(fingerprint), VoteSide.LIKE, VoteStep.PLUS_TEN)
        info.vote(listOf(fingerprint), VoteSide.DISLIKE, VoteStep.PLUS_ONE)
        info.renameBookmark(db.metadataRepository().addBookmark(fingerprint, MediaKind.IMAGE, 5_000), "Chorus")
        db.metadataRepository().addBookmark(fingerprint, MediaKind.IMAGE, 9_000)
        db.mergeGroupRepository().setGroup(MediaKind.IMAGE, listOf("fpNext", fingerprint))
        db.recentRepository().record(RecentPlayback("/played/one.mp4", 4_000, playedAtMs = 50, fingerprint = fingerprint))
    }

    @Test
    fun import_intoANewInstall_restoresEverythingButTheFilePaths() = runTest {
        fill(old)
        val json = old.metadataBackup().export()

        assertEquals(MetadataImport.Merged, new.import(json))

        assertFalse("identities must not be exported", originalFile.name in json)
        val empty = new.dumpAll().filterValues { it.isEmpty() }.keys
        assertEquals("the fixture must fill every table", emptySet<String>(), old.dumpAll().filterValues { it.isEmpty() }.keys)
        assertEquals("tables that were not restored", setOf("file_identity"), empty)
        assertEquals(json, new.metadataBackup().export())
        assertEquals(old.of(fingerprint).copy(groupId = null), new.of(fingerprint).copy(groupId = null))
        assertEquals(listOf(listOf("fpNext", fingerprint)), new.groups())
        assertEquals(listOf(5_000L to "Chorus", 9_000L to null), new.bookmarks(fingerprint))
        assertEquals(4_000L, new.recentRepository().latest("/elsewhere", fingerprint)?.lastPositionMs)
    }

    @Test
    fun import_intoANewInstall_letsReconcileFindTheFilesAgain() = runTest {
        fill(old)
        new.import(old.metadataBackup().export())
        val file = File(tmp.newFolder("new phone"), "renamed.jpg").writeAndStamp(content, 1_800_000_000_000L)

        new.fileInfoRepository().reconcile(listOf(FileStamp(file.path, file.length(), file.lastModified())))

        assertEquals("Holiday\n1", new.fileInfoRepository().observeByPath().first().getValue(file.path).alias)
    }

    @Test
    fun import_twice_changesNothingTheSecondTime() = runTest {
        fill(old)
        val json = old.metadataBackup().export()
        new.import(json)
        val once = new.dumpAll()

        assertEquals(MetadataImport.Merged, new.import(json))
        assertEquals(once, new.dumpAll())

        val before = old.dumpAll()
        old.import(json)
        assertEquals(before, old.dumpAll())
    }

    @Test
    fun import_keepsWhatExistsAndTakesVotesAndAliasesFromTheBackup() = runTest {
        fill(old)
        val info = new.fileInfoRepository()
        info.setFavorite(listOf("fpLocal"), MediaKind.VIDEO, true)
        info.setAlias("fpLocal", "Local")
        info.setAlias(fingerprint, "Replaced")
        info.vote(listOf(fingerprint, "fpLocal"), VoteSide.LIKE, VoteStep.PLUS_ONE)
        info.setCover(fingerprint, "/covers/local.png")
        info.setFavoriteFolder("/local", true)
        new.metadataRepository().addBookmark(fingerprint, MediaKind.IMAGE, 7_000)

        new.import(old.metadataBackup().export())

        assertEquals(FileInfo("fpLocal", favorite = true, alias = "Local", votes = Votes(likes = 1)), new.of("fpLocal"))
        assertEquals("Holiday\n1", new.of(fingerprint).alias)
        assertEquals(Votes(likes = 10, dislikes = 1), new.of(fingerprint).votes)
        assertEquals("/covers/local.png", new.of(fingerprint).coverPath)
        assertEquals(listOf(5_000L, 7_000L, 9_000L), new.bookmarks(fingerprint).map { it.first })
        assertEquals(setOf("/local", "/pictures"), info.observeFavoriteFolders().first())
    }

    @Test
    fun import_joinsTagsAndActorsThatAreTheSameNameSpelledDifferently() = runTest {
        fill(old)
        val tag = new.tagRepository().create(MediaKind.IMAGE, named("red hat"), TagGender.FEMALE)
        new.tagRepository().attach(listOf("fpLocal"), listOf(tag.id))
        val actor = new.actorRepository().create(named("kim_\"k\"_민"))
        new.actorRepository().attach(listOf("fpLocal"), listOf(actor.id))

        new.import(old.metadataBackup().export())

        val merged = new.tagRepository().observeTags(MediaKind.IMAGE).first().single()
        assertEquals(tag.copy(starred = true), merged.tag)
        assertEquals(3, merged.useCount)
        assertEquals(listOf(actor to 2), new.actorRepository().observeActors().first().map { it.actor to it.useCount })
    }

    @Test
    fun import_keepsALocalStarThatTheBackupDoesNotHave() = runTest {
        old.tagRepository().create(MediaKind.VIDEO, named("travel"))
        val local = new.tagRepository().create(MediaKind.VIDEO, named("travel"))
        new.tagRepository().setStarred(local.id, true)

        new.import(old.metadataBackup().export())

        assertEquals(listOf(true), new.tagRepository().observeTags(MediaKind.VIDEO).first().map { it.tag.starred })
    }

    @Test
    fun import_bookmarkAtTheSamePosition_isNotDuplicatedAndLendsItsNameToAnUnnamedOne() = runTest {
        fill(old)
        val bookmarks = new.metadataRepository()
        bookmarks.addBookmark(fingerprint, MediaKind.IMAGE, 5_000)
        new.fileInfoRepository().renameBookmark(bookmarks.addBookmark(fingerprint, MediaKind.IMAGE, 9_000), "Mine")

        new.import(old.metadataBackup().export())

        assertEquals(listOf(5_000L to "Chorus", 9_000L to "Mine"), new.bookmarks(fingerprint))
    }

    @Test
    fun import_groupWithAFileThatIsGroupedLocally_leavesTheLocalGroupAlone() = runTest {
        fill(old)
        old.mergeGroupRepository().setGroup(MediaKind.VIDEO, listOf("free1", "free2"))
        new.mergeGroupRepository().setGroup(MediaKind.IMAGE, listOf(fingerprint, "fpLocal"))

        new.import(old.metadataBackup().export())

        assertEquals(listOf(listOf(fingerprint, "fpLocal"), listOf("free1", "free2")), new.groups())
    }

    @Test
    fun import_recentPlayback_keepsWhicheverWasPlayedLast() = runTest {
        old.recentRepository().record(RecentPlayback("/a.mp4", 1_000, playedAtMs = 10))
        old.recentRepository().record(RecentPlayback("/b.mp4", 1_000, playedAtMs = 30))
        new.recentRepository().record(RecentPlayback("/a.mp4", 2_000, playedAtMs = 20))
        new.recentRepository().record(RecentPlayback("/b.mp4", 2_000, playedAtMs = 20))

        new.import(old.metadataBackup().export())

        assertEquals(
            listOf(RecentPlayback("/b.mp4", 1_000, 30), RecentPlayback("/a.mp4", 2_000, 20)),
            new.recentRepository().observeRecent(10).first(),
        )
    }

    @Test
    fun import_fromALaterVersion_isRefusedAndChangesNothing() = runTest {
        fill(old)
        fill(new)
        val before = new.dumpAll()
        val current = JSONObject(old.metadataBackup().export())
        val later = current.getInt("version") + 1

        assertEquals(MetadataImport.UnsupportedVersion(later), new.import(current.put("version", later).put("tags", "a new shape").toString()))

        assertEquals(before, new.dumpAll())
    }

    @Test
    fun import_unreadableText_isRefusedAndChangesNothing() = runTest {
        fill(old)
        fill(new)
        val before = new.dumpAll()
        val valid = old.metadataBackup().export()
        fun edited(edit: JSONObject.() -> Unit) = JSONObject(valid).apply(edit).toString()
        val unreadable = mapOf(
            "empty" to "",
            "another document" to "{\"version\": 1}",
            "cut off" to valid.dropLast(20),
            "missing part" to edited { remove("votes") },
            "unknown kind" to edited { getJSONArray("favorites").getJSONObject(0).put("kind", "HOLOGRAM") },
            "blank tag" to edited { getJSONArray("tags").getJSONObject(0).put("name", " _ ") },
            "negative votes" to edited { getJSONArray("votes").getJSONObject(0).put("likes", -5) },
            "version zero" to edited { put("version", 0) },
            "lists nested without end" to valid.replaceFirst("[", "[".repeat(200_000) + "]".repeat(199_999) + ","),
            "objects nested without end" to valid.replaceFirst("{", "{\"extra\":" + "{\"extra\":".repeat(100_000) + "0" + "}".repeat(100_000) + ","),
        )

        assertEquals(unreadable.mapValues { MetadataImport.Unreadable }, unreadable.mapValues { new.import(it.value) })

        assertEquals(before, new.dumpAll())
    }

    @Test
    fun import_thatFailsHalfway_changesNothing() = runTest {
        fill(old)
        val json = old.metadataBackup().export()
        val before = new.dumpAll()
        new.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER reject BEFORE INSERT ON recent_playback BEGIN SELECT RAISE(ABORT, 'injected'); END",
        )

        try {
            new.import(json)
            fail("the injected failure must surface")
        } catch (e: SQLException) {
            assertTrue(e.message.orEmpty(), "injected" in e.message.orEmpty())
        }

        assertEquals(before, new.dumpAll())
        new.openHelper.writableDatabase.execSQL("DROP TRIGGER reject")
        new.import(json)
        assertNotEquals(before, new.dumpAll())
    }

    @Test
    fun import_genderOnATagThatIsNotForImages_isDropped() = runTest {
        old.tagRepository().create(MediaKind.VIDEO, named("travel"))
        val json = JSONObject(old.metadataBackup().export())
        json.put("tags", JSONArray(listOf(json.getJSONArray("tags").getJSONObject(0).put("gender", "FEMALE"))))

        new.import(json.toString())

        assertEquals(listOf(TagGender.NONE), new.tagRepository().observeTags(MediaKind.VIDEO).first().map { it.tag.gender })
    }
}
