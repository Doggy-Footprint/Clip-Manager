package com.doggy.clip_manager.core.data.metadata

import com.doggy.clip_manager.core.data.repository.OfflineMediaIdentityRepository
import com.doggy.clip_manager.core.data.repository.OfflineMediaMetadataRepository
import com.doggy.clip_manager.core.database.ClipDatabase
import com.doggy.clip_manager.core.model.FileStamp
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.RecentPlayback
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class IdentityCopiesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var db: ClipDatabase
    private lateinit var identity: OfflineMediaIdentityRepository
    private lateinit var meta: OfflineMediaMetadataRepository

    private val original = patternBytes(100_000, 1)
    private val edited = patternBytes(100_500, 5)
    private val t0 = 1_700_000_000_000L

    @Before
    fun setUp() {
        db = newInMemoryDatabase()
        identity = db.identityRepository()
        meta = db.metadataRepository()
    }

    @After
    fun tearDown() = db.close()

    private fun file(name: String, bytes: ByteArray): File = File(tmp.root, name).writeAndStamp(bytes, t0)

    private suspend fun resolved(file: File): String = checkNotNull(identity.resolve(file.path))

    private suspend fun positions(fp: String) = meta.observeBookmarks(fp).first().map { it.position }

    private fun identifiedPaths(): Set<String?> = db.dump("file_identity").mapTo(mutableSetOf()) { it.first() }

    @Test
    fun resolve_twoCopies_shareOneFingerprintAndBothPathsStayKnown() = runTest {
        val a = file("a.mp4", original)
        val b = file("b.mp4", original)

        val shared = resolved(a)

        assertEquals(shared, resolved(b))
        assertEquals(setOf(a.path, b.path), identifiedPaths())
        meta.toggleFavorite(shared, MediaKind.VIDEO)
        assertTrue(meta.observeFavorite(resolved(b)).first())
    }

    @Test
    fun resolve_oneOfTwoCopiesChanged_givesTheChangedFileACopyAndLeavesTheOtherItsMetadata() = runTest {
        val a = file("a.mp4", original)
        val b = file("b.mp4", original)
        val shared = resolved(a)
        resolved(b)
        meta.toggleFavorite(shared, MediaKind.VIDEO)
        meta.addBookmark(shared, MediaKind.VIDEO, 4_000)

        b.writeAndStamp(edited, t0 + 9_000)
        val changed = resolved(b)

        for (fingerprint in listOf(shared, changed)) {
            assertTrue(meta.observeFavorite(fingerprint).first())
            assertEquals(listOf(4_000L), positions(fingerprint))
        }
        assertEquals(shared, resolved(a))
    }

    @Test
    fun resolve_fileChangedAfterItsOnlyCopyWasDeleted_movesTheMetadata() = runTest {
        val a = file("a.mp4", original)
        val b = file("b.mp4", original)
        val shared = resolved(a)
        resolved(b)
        meta.toggleFavorite(shared, MediaKind.VIDEO)
        assertTrue(a.delete())

        b.writeAndStamp(edited, t0 + 9_000)
        val changed = resolved(b)

        assertTrue(meta.observeFavorite(changed).first())
        assertFalse(meta.observeFavorite(shared).first())
        assertEquals(setOf<String?>(b.path), identifiedPaths())
    }

    @Test
    fun resolve_changedContent_keepsTheResumePositionOfThatPathOnly() = runTest {
        val a = file("a.mp4", original)
        val b = file("b.mp4", original)
        val shared = resolved(a)
        resolved(b)
        val recents = db.recentRepository()
        recents.record(RecentPlayback(a.path, 1_000, playedAtMs = 1, fingerprint = shared))
        recents.record(RecentPlayback(b.path, 2_000, playedAtMs = 2, fingerprint = shared))

        b.writeAndStamp(edited, t0 + 9_000)
        val changed = resolved(b)

        assertEquals(2_000L, recents.latest("/elsewhere/b.mp4", changed)?.lastPositionMs)
        assertEquals(1_000L, recents.latest("/elsewhere/a.mp4", shared)?.lastPositionMs)
    }

    @Test
    fun reconcile_bothCopiesChangedByAnotherApp_eachKeepsTheMetadataAndItsOwnResumePosition() = runTest {
        val a = file("a.mp4", original)
        val b = file("b.mp4", original)
        val shared = resolved(a)
        resolved(b)
        meta.toggleFavorite(shared, MediaKind.VIDEO)
        meta.addBookmark(shared, MediaKind.VIDEO, 4_000)
        val recents = db.recentRepository()
        recents.record(RecentPlayback(a.path, 1_000, playedAtMs = 1, fingerprint = shared))
        recents.record(RecentPlayback(b.path, 2_000, playedAtMs = 2, fingerprint = shared))
        a.writeAndStamp(patternBytes(100_000, 6), t0 + 9_000)
        b.writeAndStamp(patternBytes(100_000, 7), t0 + 9_000)

        identity.reconcile(listOf(a, b).map { FileStamp(it.path, it.length(), it.lastModified()) })

        for ((file, position) in listOf(a to 1_000L, b to 2_000L)) {
            val fingerprint = resolved(file)
            assertTrue(file.name, meta.observeFavorite(fingerprint).first())
            assertEquals(file.name, listOf(4_000L), positions(fingerprint))
            assertEquals(file.name, position, recents.latest("/elsewhere/${file.name}", fingerprint)?.lastPositionMs)
        }
        assertFalse(meta.observeFavorite(shared).first())
    }

    @Test
    fun resolve_newFileWhereAFileMovedAwayByAnotherAppUsedToBe_doesNotInheritItsMetadata() = runTest {
        val before = file("a.mp4", original)
        val fingerprint = resolved(before)
        meta.toggleFavorite(fingerprint, MediaKind.VIDEO)
        val after = File(tmp.root, "moved.mp4")
        assertTrue(before.renameTo(after))
        assertNotNull(identity.resolve(after.path))

        val newcomer = resolved(file("a.mp4", edited))

        assertFalse(meta.observeFavorite(newcomer).first())
        assertTrue(meta.observeFavorite(fingerprint).first())
    }
}
