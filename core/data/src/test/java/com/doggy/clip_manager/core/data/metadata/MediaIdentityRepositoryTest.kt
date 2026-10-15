package com.doggy.clip_manager.core.data.metadata

import com.doggy.clip_manager.core.data.repository.OfflineMediaIdentityRepository
import com.doggy.clip_manager.core.data.repository.OfflineMediaMetadataRepository
import com.doggy.clip_manager.core.database.ClipDatabase
import com.doggy.clip_manager.core.model.MediaKind
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * V3 (decision table over resolve) plus V4 (rekey merge partitions) and V5 (rekey rollback).
 * Expected fingerprints always come from [referenceFingerprint] (MessageDigest oracle).
 * Cache-hit is observed black-box: a same-size/same-mtime file whose head byte was changed
 * must still return the old fingerprint (a recomputation would return the new one).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaIdentityRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var db: ClipDatabase
    private lateinit var identity: OfflineMediaIdentityRepository
    private lateinit var meta: OfflineMediaMetadataRepository
    private var opens = 0

    private val t0 = 1_700_000_000_000L

    @Before
    fun setUp() {
        db = newInMemoryDatabase()
        opens = 0
        identity = db.identityRepository { opens++; java.io.FileInputStream(it) }
        meta = db.metadataRepository()
    }

    @After
    fun tearDown() = db.close()

    private fun file(name: String, bytes: ByteArray, mtime: Long = t0): File =
        File(tmp.root, name).writeAndStamp(bytes, mtime)

    private suspend fun positions(fp: String) = meta.observeBookmarks(fp).first().map { it.position }

    private fun anyRowHas(table: String, value: String) = db.dump(table).any { row -> value in row }

    // ---- V3 ----

    @Test
    fun resolve_V3_R_hit_secondCallReturnsCachedFingerprintWithoutRecomputing() = runTest {
        val a = patternBytes(100_000, 1)
        val f = file("hit.bin", a)
        val first = identity.resolve(f.absolutePath)
        assertEquals(referenceFingerprint(a), first)
        assertTrue("first resolve must open the file", opens > 0)
        opens = 0

        val b = a.copyOf().also { it[0] = (it[0] + 1).toByte() }
        f.writeBytes(b)
        assertTrue(f.setLastModified(t0))
        assertEquals(a.size.toLong(), f.length())
        assertNotEquals(referenceFingerprint(a), referenceFingerprint(b))

        assertEquals(referenceFingerprint(a), identity.resolve(f.absolutePath))
        assertEquals("Q2: cache hit must open zero streams", 0, opens)
    }

    @Test
    fun resolve_V3_R_changed_same_fp_mtimeOnlyChangeKeepsFingerprintAndMetadata() = runTest {
        val a = patternBytes(90_000, 2)
        val f = file("touch.bin", a)
        val fp = identity.resolve(f.absolutePath)!!
        meta.toggleFavorite(fp, MediaKind.VIDEO)
        meta.addBookmark(fp, MediaKind.VIDEO, 4_000)

        assertTrue(f.setLastModified(t0 + 60_000))

        assertEquals(fp, identity.resolve(f.absolutePath))
        assertTrue(meta.observeFavorite(fp).first())
        assertEquals(listOf(4_000L), positions(fp))
    }

    @Test
    fun resolve_V3_R_changed_new_fp_C6_dataMovesToNewFingerprintAndOldIsEmpty() = runTest {
        val a = patternBytes(100_000, 1)
        val b = patternBytes(100_500, 5)
        val f = file("edit.bin", a)
        val oldFp = identity.resolve(f.absolutePath)!!
        meta.toggleFavorite(oldFp, MediaKind.VIDEO)
        meta.addBookmark(oldFp, MediaKind.VIDEO, 2_000)
        meta.addBookmark(oldFp, MediaKind.VIDEO, 1_000)

        f.writeAndStamp(b, t0 + 10_000)
        val newFp = identity.resolve(f.absolutePath)

        assertEquals(referenceFingerprint(b), newFp)
        assertNotEquals(oldFp, newFp)
        assertTrue(meta.observeFavorite(newFp!!).first())
        assertEquals(listOf(1_000L, 2_000L), positions(newFp))
        assertFalse(meta.observeFavorite(oldFp).first())
        assertEquals(emptyList<Long>(), positions(oldFp))
    }

    @Test
    fun resolve_V3_E1_changed_sameSizeDifferentMtime_rekeysToNewFingerprint() = runTest {
        val a = patternBytes(100_000, 1)
        val b = patternBytes(100_000, 5)
        val f = file("same-size.bin", a)
        val oldFp = identity.resolve(f.absolutePath)!!
        meta.toggleFavorite(oldFp, MediaKind.VIDEO)
        meta.addBookmark(oldFp, MediaKind.VIDEO, 1_000)

        f.writeAndStamp(b, t0 + 10_000)

        assertEquals(referenceFingerprint(b), identity.resolve(f.absolutePath))
        val newFp = referenceFingerprint(b)
        assertTrue(meta.observeFavorite(newFp).first())
        assertEquals(listOf(1_000L), positions(newFp))
        assertEquals(emptyList<Long>(), positions(oldFp))
    }

    @Test
    fun resolve_V3_E1_changed_differentSizeSameMtime_rekeysToNewFingerprint() = runTest {
        val a = patternBytes(100_000, 1)
        val b = patternBytes(100_321, 5)
        val f = file("same-mtime.bin", a)
        val oldFp = identity.resolve(f.absolutePath)!!
        meta.toggleFavorite(oldFp, MediaKind.VIDEO)
        meta.addBookmark(oldFp, MediaKind.VIDEO, 2_000)

        f.writeAndStamp(b, t0)

        val newFp = referenceFingerprint(b)
        assertEquals(newFp, identity.resolve(f.absolutePath))
        assertTrue(meta.observeFavorite(newFp).first())
        assertEquals(listOf(2_000L), positions(newFp))
        assertEquals(emptyList<Long>(), positions(oldFp))
    }

    @Test
    fun resolve_V3_E2_openThrowsOnExistingUncachedFile_returnsNullAndDbUnchanged() = runTest {
        val seeded = file("seed2.bin", patternBytes(66_000, 1))
        val seededFp = identity.resolve(seeded.absolutePath)!!
        meta.toggleFavorite(seededFp, MediaKind.VIDEO)
        val before = db.dumpAll()
        val victim = file("unreadable.bin", patternBytes(70_000, 3))
        val failing = db.identityRepository { throw java.io.IOException("injected open failure") }

        assertNull(failing.resolve(victim.absolutePath))
        assertEquals(before, db.dumpAll())
    }

    @Test
    fun resolve_V3_E2_readFailsMidStreamOnCachedChangedFile_returnsNullAndOldMetadataIntact() = runTest {
        val f = file("midfail.bin", patternBytes(100_000, 1))
        val oldFp = identity.resolve(f.absolutePath)!!
        meta.toggleFavorite(oldFp, MediaKind.VIDEO)
        meta.addBookmark(oldFp, MediaKind.VIDEO, 1_500)
        f.writeAndStamp(patternBytes(100_400, 5), t0 + 20_000)
        val before = db.dumpAll()
        val failing = db.identityRepository {
            object : java.io.InputStream() {
                private var served = false
                override fun read(): Int = fail()
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    if (served) fail()
                    served = true
                    val n = minOf(len, 100)
                    for (i in 0 until n) b[off + i] = 1
                    return n
                }
                override fun skip(n: Long): Long = fail()
                private fun fail(): Nothing = throw java.io.IOException("injected mid-read failure")
            }
        }

        assertNull(failing.resolve(f.absolutePath))
        assertEquals(before, db.dumpAll())
        assertTrue(meta.observeFavorite(oldFp).first())
        assertEquals(listOf(1_500L), positions(oldFp))
    }

    @Test
    fun resolve_V3_R_new_path_known_fp_F4_movedFileKeepsFingerprintAndUpdatesLastKnownPath() = runTest {
        val a = patternBytes(80_000, 7)
        val old = file("before.bin", a)
        val oldPath = old.absolutePath
        val fp = identity.resolve(oldPath)!!
        meta.toggleFavorite(fp, MediaKind.VIDEO)
        val rowsBefore = db.dump("file_identity").size
        assertTrue(anyRowHas("file_identity", oldPath))

        val moved = File(tmp.root, "after.bin")
        assertTrue(old.renameTo(moved))

        assertEquals(fp, identity.resolve(moved.absolutePath))
        assertEquals(rowsBefore, db.dump("file_identity").size)
        assertTrue(anyRowHas("file_identity", moved.absolutePath))
        assertFalse(anyRowHas("file_identity", oldPath))
        assertTrue(meta.observeFavorite(fp).first())
    }

    @Test
    fun resolve_V3_R_new_path_new_fp_addsRowWithComputedFingerprint() = runTest {
        file("known.bin", patternBytes(70_000, 1))
        identity.resolve(File(tmp.root, "known.bin").absolutePath)
        val rowsBefore = db.dump("file_identity").size
        val bytes = patternBytes(70_001, 11)
        val f = file("fresh.bin", bytes)

        val fp = identity.resolve(f.absolutePath)

        assertEquals(referenceFingerprint(bytes), fp)
        assertEquals(rowsBefore + 1, db.dump("file_identity").size)
        assertTrue(anyRowHas("file_identity", f.absolutePath))
        assertTrue(anyRowHas("file_identity", fp!!))
    }

    @Test
    fun resolve_V3_R_missing_C9_nonexistentPathReturnsNullAndLeavesDatabaseUntouched() = runTest {
        val seeded = file("seed.bin", patternBytes(66_000, 1))
        val fp = identity.resolve(seeded.absolutePath)!!
        meta.toggleFavorite(fp, MediaKind.VIDEO)
        meta.addBookmark(fp, MediaKind.VIDEO, 500)
        val before = db.dumpAll()

        assertNull(identity.resolve(File(tmp.root, "does-not-exist.bin").absolutePath))
        assertEquals(before, db.dumpAll())
    }

    @Test
    fun resolve_V3_R_missing_F6_directoryPathReturnsNullWithoutThrowing() = runTest {
        val dir = tmp.newFolder("a-directory")
        val before = db.dumpAll()

        assertNull(identity.resolve(dir.absolutePath))
        assertEquals(before, db.dumpAll())
    }

    @Test
    fun resolve_V3_R_missing_C9_cachedFileDeletedReturnsNullAndKeepsMetadata() = runTest {
        val f = file("gone.bin", patternBytes(66_000, 4))
        val fp = identity.resolve(f.absolutePath)!!
        meta.toggleFavorite(fp, MediaKind.VIDEO)
        val before = db.dumpAll()
        assertTrue(f.delete())

        assertNull(identity.resolve(f.absolutePath))
        assertEquals(before, db.dumpAll())
        assertTrue(meta.observeFavorite(fp).first())
    }

    // ---- V4: rekey merge partitions (target = data already under the new fingerprint) ----

    private data class Setup(val oldFp: String, val newFp: String, val path: String)

    /** Builds old-fp data on [path], seeds the target fingerprint via a second file, then edits [path] into the target's content. */
    private suspend fun rekeySetup(
        oldFav: Boolean,
        oldMarks: List<Long>,
        targetFav: Boolean,
        targetMarks: List<Long>,
    ): Setup {
        val oldBytes = patternBytes(100_000, 1)
        val newBytes = patternBytes(100_777, 5)
        val f = file("subject.bin", oldBytes)
        val oldFp = identity.resolve(f.absolutePath)!!
        val other = file("target.bin", newBytes)
        val newFp = identity.resolve(other.absolutePath)!!
        assertEquals(referenceFingerprint(newBytes), newFp)
        if (oldFav) meta.toggleFavorite(oldFp, MediaKind.VIDEO)
        oldMarks.forEach { meta.addBookmark(oldFp, MediaKind.VIDEO, it) }
        if (targetFav) meta.toggleFavorite(newFp, MediaKind.VIDEO)
        targetMarks.forEach { meta.addBookmark(newFp, MediaKind.VIDEO, it) }
        f.writeAndStamp(newBytes, t0 + 5_000)
        return Setup(oldFp, newFp, f.absolutePath)
    }

    @Test
    fun rekey_V4_target_empty_C6_everythingMovesToNewFingerprint() = runTest {
        val s = rekeySetup(oldFav = true, oldMarks = listOf(2_000, 1_000), targetFav = false, targetMarks = emptyList())

        assertEquals(s.newFp, identity.resolve(s.path))

        assertTrue(meta.observeFavorite(s.newFp).first())
        assertEquals(listOf(1_000L, 2_000L), positions(s.newFp))
        assertFalse(meta.observeFavorite(s.oldFp).first())
        assertEquals(emptyList<Long>(), positions(s.oldFp))
    }

    @Test
    fun rekey_V4_target_has_bookmarks_C7_bookmarksAreUnionedAndFavoriteOrdered() = runTest {
        val s = rekeySetup(oldFav = true, oldMarks = listOf(1_000, 3_000), targetFav = false, targetMarks = listOf(2_000))

        assertEquals(s.newFp, identity.resolve(s.path))

        assertEquals(listOf(1_000L, 2_000L, 3_000L), positions(s.newFp))
        assertTrue(meta.observeFavorite(s.newFp).first())
        assertEquals(emptyList<Long>(), positions(s.oldFp))
        assertFalse(meta.observeFavorite(s.oldFp).first())
    }

    @Test
    fun rekey_V4_target_has_favorite_C7_targetFavoriteSurvivesOldNonFavorite() = runTest {
        val s = rekeySetup(oldFav = false, oldMarks = listOf(1_000), targetFav = true, targetMarks = emptyList())

        assertEquals(s.newFp, identity.resolve(s.path))

        assertTrue(meta.observeFavorite(s.newFp).first())
        assertEquals(listOf(1_000L), positions(s.newFp))
        assertEquals(emptyList<Long>(), positions(s.oldFp))
    }

    @Test
    fun rekey_V4_both_favorite_C7_favoriteStaysTrueNotToggled() = runTest {
        val s = rekeySetup(oldFav = true, oldMarks = listOf(1_000), targetFav = true, targetMarks = listOf(2_000))

        assertEquals(s.newFp, identity.resolve(s.path))

        assertTrue(meta.observeFavorite(s.newFp).first())
        assertEquals(listOf(1_000L, 2_000L), positions(s.newFp))
        assertFalse(meta.observeFavorite(s.oldFp).first())
    }

    // ---- V5: failure injected mid-rekey through SQLite triggers (implementation-agnostic) ----

    private suspend fun assertRekeyFailureRollsBack(failingTable: String) {
        val oldBytes = patternBytes(100_000, 1)
        val newBytes = patternBytes(100_500, 5)
        val f = file("rollback-$failingTable.bin", oldBytes)
        val oldFp = identity.resolve(f.absolutePath)!!
        meta.toggleFavorite(oldFp, MediaKind.VIDEO)
        meta.addBookmark(oldFp, MediaKind.VIDEO, 1_000)
        meta.addBookmark(oldFp, MediaKind.VIDEO, 2_000)
        val newFp = referenceFingerprint(newBytes)
        f.writeAndStamp(newBytes, t0 + 7_000)

        val sql = db.openHelper.writableDatabase
        for (op in listOf("INSERT", "UPDATE", "DELETE")) {
            sql.execSQL("CREATE TRIGGER inject_${failingTable}_$op BEFORE $op ON $failingTable BEGIN SELECT RAISE(ABORT, 'injected'); END")
        }
        runCatching { identity.resolve(f.absolutePath) }

        val ctx = "failing table=$failingTable"
        assertTrue(ctx, meta.observeFavorite(oldFp).first())
        assertEquals(ctx, listOf(1_000L, 2_000L), positions(oldFp))
        assertFalse(ctx, meta.observeFavorite(newFp).first())
        assertEquals(ctx, emptyList<Long>(), positions(newFp))

        for (op in listOf("INSERT", "UPDATE", "DELETE")) sql.execSQL("DROP TRIGGER inject_${failingTable}_$op")
        assertEquals(ctx, newFp, identity.resolve(f.absolutePath))
        assertTrue(ctx, meta.observeFavorite(newFp).first())
        assertEquals(ctx, listOf(1_000L, 2_000L), positions(newFp))
        assertEquals(ctx, emptyList<Long>(), positions(oldFp))
    }

    @Test
    fun rekey_V5_failureWritingBookmarks_oldDataPreserved() = runTest { assertRekeyFailureRollsBack("bookmark") }

    @Test
    fun rekey_V5_failureWritingFavorite_oldDataPreserved() = runTest { assertRekeyFailureRollsBack("favorite") }

    @Test
    fun rekey_V5_failureWritingFileIdentity_oldDataPreserved() = runTest { assertRekeyFailureRollsBack("file_identity") }
}
