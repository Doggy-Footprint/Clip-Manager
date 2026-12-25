package com.doggy.clip_manager.core.data.metadata

import com.doggy.clip_manager.core.data.repository.OfflineMediaIdentityRepository
import com.doggy.clip_manager.core.data.repository.OfflineRecentPlaybackRepository
import com.doggy.clip_manager.core.database.ClipDatabase
import com.doggy.clip_manager.core.database.model.FavoriteFolderEntity
import com.doggy.clip_manager.core.model.RecentPlayback
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
class IdentityMoveTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var db: ClipDatabase
    private lateinit var identity: OfflineMediaIdentityRepository
    private lateinit var recents: OfflineRecentPlaybackRepository
    private var opens = 0

    @Before
    fun setUp() {
        db = newInMemoryDatabase()
        opens = 0
        identity = db.identityRepository { opens++; it.inputStream() }
        recents = db.recentRepository()
    }

    @After
    fun tearDown() = db.close()

    private suspend fun recentPaths() = recents.observeRecent(100).first().map { it.path }.toSet()

    @Test
    fun onMoved_file_isKnownAtItsNewPathWithoutReadingItAgain() = runTest {
        val old = File(tmp.root, "a.mp4").writeAndStamp(patternBytes(70_000), 1_700_000_000_000L)
        val fingerprint = identity.resolve(old.path)
        val moved = File(tmp.root, "b.mp4")
        assertTrue(old.renameTo(moved))
        opens = 0

        identity.onMoved(old.path, moved.path)

        assertEquals(fingerprint, identity.resolve(moved.path))
        assertEquals(0, opens)
        assertEquals(listOf(moved.path), db.dump("file_identity").map { it.first() })
    }

    @Test
    fun onMoved_fileKnownOnlyFromPlayback_movesItsResumePosition() = runTest {
        recents.record(RecentPlayback("/v/a.mp4", 9_000, playedAtMs = 1))

        identity.onMoved("/v/a.mp4", "/w/b.mp4")

        assertEquals(9_000L, recents.latest("/w/b.mp4", null)?.lastPositionMs)
        assertNull(recents.latest("/v/a.mp4", null))
    }

    @Test
    fun onMoved_folder_rewritesEverythingBelowItAndNothingBesideIt() = runTest {
        for (path in listOf("/v/50%_a/x.mp4", "/v/50%_a/deep/y.mp4", "/v/50%_ab/x.mp4", "/v/50%xa/x.mp4", "/v/50%_a.mp4")) {
            recents.record(RecentPlayback(path, 1, playedAtMs = 1))
        }
        for (path in listOf("/v/50%_a", "/v/50%_a/deep", "/v/50%_ab")) db.favoriteDao().insertFolder(FavoriteFolderEntity(path))

        identity.onMoved("/v/50%_a", "/w/\uD83C\uDFAC new")

        assertEquals(
            setOf("/w/\uD83C\uDFAC new/x.mp4", "/w/\uD83C\uDFAC new/deep/y.mp4", "/v/50%_ab/x.mp4", "/v/50%xa/x.mp4", "/v/50%_a.mp4"),
            recentPaths(),
        )
        assertEquals(
            setOf("/w/\uD83C\uDFAC new", "/w/\uD83C\uDFAC new/deep", "/v/50%_ab"),
            db.favoriteDao().observeFolders().first().toSet(),
        )
    }

    @Test
    fun onMoved_folderWithAnEmojiInItsName_keepsTheRestOfEachPath() = runTest {
        recents.record(RecentPlayback("/v/\uD83C\uDFAC/x.mp4", 1, playedAtMs = 1))

        identity.onMoved("/v/\uD83C\uDFAC", "/v/plain")

        assertEquals(setOf("/v/plain/x.mp4"), recentPaths())
    }

    @Test
    fun onMoved_ontoAPathThatWasPlayedBefore_keepsTheMovedFilesPosition() = runTest {
        recents.record(RecentPlayback("/v/a.mp4", 9_000, playedAtMs = 1))
        recents.record(RecentPlayback("/v/replaced.mp4", 5, playedAtMs = 2))

        identity.onMoved("/v/a.mp4", "/v/replaced.mp4")

        assertEquals(listOf(RecentPlayback("/v/replaced.mp4", 9_000, 1)), recents.observeRecent(10).first())
    }

    @Test
    fun onMoved_fileChangedBeforeTheMove_isReadAgainInsteadOfKeepingItsOldFingerprint() = runTest {
        val old = File(tmp.root, "a.mp4").writeAndStamp(patternBytes(70_000), 1_700_000_000_000L)
        identity.resolve(old.path)
        val edited = patternBytes(70_500, 7)
        old.writeAndStamp(edited, 1_700_000_009_000L)
        val moved = File(tmp.root, "b.mp4")
        assertTrue(old.renameTo(moved))

        identity.onMoved(old.path, moved.path)

        assertEquals(referenceFingerprint(edited), identity.resolve(moved.path))
    }
}
