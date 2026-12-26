package com.doggy.clip_manager.core.data.metadata

import com.doggy.clip_manager.core.data.repository.OfflineMediaIdentityRepository
import com.doggy.clip_manager.core.data.repository.OfflineMediaMetadataRepository
import com.doggy.clip_manager.core.database.ClipDatabase
import com.doggy.clip_manager.core.model.FileStamp
import com.doggy.clip_manager.core.model.MediaKind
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
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReconcileTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var db: ClipDatabase
    private lateinit var identity: OfflineMediaIdentityRepository
    private lateinit var meta: OfflineMediaMetadataRepository
    private val opened = mutableListOf<String>()

    private val content = patternBytes(80_000, 1)
    private val t0 = 1_700_000_000_123L

    @Before
    fun setUp() {
        db = newInMemoryDatabase()
        identity = db.identityRepository { opened += it.name; it.inputStream() }
        meta = db.metadataRepository()
    }

    @After
    fun tearDown() = db.close()

    private fun file(name: String, bytes: ByteArray, mtime: Long = t0) = File(tmp.root, name).writeAndStamp(bytes, mtime)

    private fun File.stamp() = FileStamp(path, length(), lastModified())

    private fun fingerprintsByPath(): Map<String?, String?> = db.dump("file_identity").associate { it[0] to it[1] }

    @Test
    fun reconcile_fileMovedByAnotherApp_isFoundAgainAtItsNewPath() = runTest {
        val before = file("before.mp4", content)
        val fingerprint = checkNotNull(identity.resolve(before.path))
        meta.toggleFavorite(fingerprint, MediaKind.VIDEO)
        val after = File(tmp.newFolder("elsewhere"), "after.mp4")
        assertTrue(before.renameTo(after))

        identity.reconcile(listOf(after.stamp()))

        assertEquals(mapOf<String?, String?>(after.path to fingerprint), fingerprintsByPath())
        assertTrue(meta.observeFavorite(fingerprint).first())
    }

    @Test
    fun reconcile_neverOpensAFileWhoseSizeMatchesNoKnownContent() = runTest {
        identity.resolve(file("known.mp4", content).path)
        opened.clear()
        val sameSize = file("same-size.mp4", patternBytes(80_000, 2))
        val otherSize = file("other-size.mp4", patternBytes(80_001, 3))

        identity.reconcile(listOf(sameSize.stamp(), otherSize.stamp()))

        assertEquals(listOf("same-size.mp4"), opened)
        assertFalse(otherSize.path in fingerprintsByPath())
    }

    @Test
    fun reconcile_listedSizeIsOutOfDateAndTheRealSizeMatchesNothing_doesNotOpenTheFile() = runTest {
        identity.resolve(file("known.mp4", content).path)
        opened.clear()
        val grown = file("grown.mp4", patternBytes(90_000, 2))

        identity.reconcile(listOf(FileStamp(grown.path, content.size.toLong(), t0)))

        assertEquals(emptyList<String>(), opened)
    }

    @Test
    fun reconcile_again_opensNothing() = runTest {
        identity.resolve(file("known.mp4", content).path)
        val listing = listOf(file("copy.mp4", content), file("same-size.mp4", patternBytes(80_000, 2))).map { it.stamp() }
        identity.reconcile(listing)
        opened.clear()

        identity.reconcile(listing)

        assertEquals(emptyList<String>(), opened)
    }

    @Test
    fun reconcile_listingWithTimesInWholeSeconds_countsAsUnchanged() = runTest {
        val known = file("known.mp4", content)
        identity.resolve(known.path)
        opened.clear()

        identity.reconcile(listOf(FileStamp(known.path, known.length(), known.lastModified() / 1_000 * 1_000)))

        assertEquals(emptyList<String>(), opened)
    }

    @Test
    fun reconcile_unreadableFile_doesNotStopTheOthers() = runTest {
        val fingerprint = identity.resolve(file("known.mp4", content).path)
        val locked = file("locked.mp4", content)
        val copy = file("copy.mp4", content)
        val flaky = db.identityRepository { if (it.name == "locked.mp4") throw IOException("injected") else it.inputStream() }

        flaky.reconcile(listOf(locked.stamp(), copy.stamp()))

        assertEquals(fingerprint, fingerprintsByPath()[copy.path])
        assertFalse(locked.path in fingerprintsByPath())
    }

    @Test
    fun reconcile_fileReplacedAfterItsContentMovedElsewhere_leavesTheMetadataWithTheMovedFile() = runTest {
        val slot = file("slot.mp4", content)
        val fingerprint = checkNotNull(identity.resolve(slot.path))
        identity.resolve(file("other.mp4", patternBytes(80_000, 2)).path)
        meta.toggleFavorite(fingerprint, MediaKind.VIDEO)
        val moved = File(tmp.root, "moved.mp4")
        assertTrue(slot.renameTo(moved))
        file("slot.mp4", patternBytes(80_000, 3), t0 + 50_000)

        identity.reconcile(listOf(slot.stamp(), moved.stamp()))

        assertEquals(fingerprint, fingerprintsByPath()[moved.path])
        assertTrue(meta.observeFavorite(fingerprint).first())
    }

    @Test
    fun reconcile_replacedFileListedLongBeforeTheMovedOne_leavesTheMetadataWithTheMovedFile() = runTest {
        val slot = file("slot.mp4", content)
        val fingerprint = checkNotNull(identity.resolve(slot.path))
        meta.toggleFavorite(fingerprint, MediaKind.VIDEO)
        val moved = File(tmp.root, "moved.mp4")
        assertTrue(slot.renameTo(moved))
        file("slot.mp4", patternBytes(80_000, 3), t0 + 50_000)
        val between = (1..200).map { file("between-$it.mp4", patternBytes(80_000, 2)) }

        identity.reconcile((listOf(slot) + between + moved).map { it.stamp() })

        assertEquals(fingerprint, fingerprintsByPath()[moved.path])
        assertTrue(meta.observeFavorite(fingerprint).first())
    }

    @Test
    fun reconcile_moreFilesThanOneQueryCanName_identifiesThemAll() = runTest {
        val small = patternBytes(10, 1)
        identity.resolve(file("known.bin", small).path)
        val copies = (1..1_100).map { file("copy-$it.bin", small) }

        identity.reconcile(copies.map { it.stamp() })

        assertEquals(1_101, fingerprintsByPath().size)
    }
}
