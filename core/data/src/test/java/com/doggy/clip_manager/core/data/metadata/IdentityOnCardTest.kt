package com.doggy.clip_manager.core.data.metadata

import android.content.Context
import android.os.Environment
import android.os.Process
import android.os.storage.StorageManager
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.repository.FileInfoRepository
import com.doggy.clip_manager.core.data.repository.OfflineMediaIdentityRepository
import com.doggy.clip_manager.core.database.ClipDatabase
import com.doggy.clip_manager.core.database.model.FileIdentityEntity
import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.FileStamp
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.VoteSide
import com.doggy.clip_manager.core.model.VoteStep
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.shadows.StorageVolumeBuilder
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class IdentityOnCardTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var db: ClipDatabase
    private lateinit var identity: OfflineMediaIdentityRepository
    private lateinit var info: FileInfoRepository
    private lateinit var card: File
    private lateinit var internal: File

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val drawer get() = File(tmp.root, "ejected card")
    private val original = patternBytes(100_000, 1)
    private val edited = patternBytes(100_500, 5)
    private val t0 = 1_700_000_000_000L

    @Before
    fun setUp() {
        db = newInMemoryDatabase()
        identity = db.deviceIdentityRepository()
        info = db.fileInfoRepository(identity)
        internal = Environment.getExternalStorageDirectory()
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        card = tmp.newFolder("1A2B-3C4D")
        reportCard(Environment.MEDIA_MOUNTED)
    }

    @After
    fun tearDown() = db.close()

    private fun reportCard(state: String) = shadowOf(context.getSystemService(StorageManager::class.java)).run {
        resetStorageVolumeList()
        addStorageVolume(StorageVolumeBuilder(card.name, card, "SD", Process.myUserHandle(), state).setIsPrimary(false).setIsRemovable(true).build())
    }

    private fun ejectCard() {
        assertTrue(card.renameTo(drawer))
        reportCard(Environment.MEDIA_UNMOUNTED)
    }

    private fun insertCard() {
        assertTrue(drawer.renameTo(card))
        reportCard(Environment.MEDIA_MOUNTED)
    }

    private suspend fun resolved(file: File): String = checkNotNull(identity.resolve(file.path))

    private suspend fun byPath(): Map<String, FileInfo> = info.observeByPath().first()

    private suspend fun bookmarks(fingerprint: String) =
        db.metadataRepository().observeBookmarks(fingerprint).first().map { it.position to it.name }

    private suspend fun storeEverythingFor(fingerprint: String) {
        val tags = db.tagRepository()
        val actors = db.actorRepository()
        tags.attach(listOf(fingerprint), listOf(tags.create(MediaKind.VIDEO, named("travel")).id))
        actors.attach(listOf(fingerprint), listOf(actors.create(named("Kim")).id))
        db.mergeGroupRepository().setGroup(MediaKind.VIDEO, listOf(fingerprint, "next part"))
        info.setFavorite(listOf(fingerprint), MediaKind.VIDEO, true)
        info.setAlias(fingerprint, "Holiday")
        info.setCover(fingerprint, "/covers/a.gif")
        info.vote(listOf(fingerprint), VoteSide.LIKE, VoteStep.PLUS_TEN)
        info.renameBookmark(db.metadataRepository().addBookmark(fingerprint, MediaKind.VIDEO, 5_000), "Chorus")
    }

    private suspend fun cardCopyKeepsEverything(followChange: suspend (File) -> Unit) {
        val kept = File(card, "a.mp4").writeAndStamp(original, t0)
        val changing = File(internal, "a.mp4").writeAndStamp(original, t0)
        val shared = resolved(kept)
        assertEquals(shared, resolved(changing))
        storeEverythingFor(shared)
        val before = byPath().getValue(kept.path)

        ejectCard()
        changing.writeAndStamp(edited, t0 + 9_000)
        followChange(changing)
        insertCard()

        assertEquals(before, byPath()[kept.path])
        assertEquals(listOf(5_000L to "Chorus"), bookmarks(shared))
        assertEquals(shared, resolved(kept))
        val changed = byPath().getValue(changing.path)
        assertNotEquals(shared, changed.fingerprint)
        assertEquals(before.copy(fingerprint = changed.fingerprint), changed)
        assertEquals(listOf(5_000L to "Chorus"), bookmarks(changed.fingerprint))
    }

    @Test
    fun copyOnAnEjectedCard_keepsEverythingWhenTheOtherCopyIsOpenedAfterAChange() = runTest {
        cardCopyKeepsEverything { resolved(it) }
    }

    @Test
    fun copyOnAnEjectedCard_keepsEverythingWhenTheOtherCopyIsListedAfterAChange() = runTest {
        db.metadataTransactionDao().record(listOf(sameSizeAs(edited))) { true }

        cardCopyKeepsEverything { info.reconcile(listOf(FileStamp(it.path, it.length(), it.lastModified()))) }
    }

    private fun sameSizeAs(bytes: ByteArray) =
        FileIdentityEntity("/other/of same size.mp4", "other", bytes.size.toLong(), 1)

    @Test
    fun copyOnAnEjectedCard_staysKnownWhenAnotherCopyIsFound() = runTest {
        val onCard = File(card, "a.mp4").writeAndStamp(original, t0)
        info.setAlias(resolved(onCard), "Holiday")

        ejectCard()
        resolved(File(internal, "a.mp4").writeAndStamp(original, t0))
        insertCard()

        assertEquals("Holiday", byPath()[onCard.path]?.alias)
    }

    @Test
    fun fileDeletedFromMountedStorage_leavesItsInformationToTheChangedCopy() = runTest {
        for ((index, volume) in listOf(internal, card, context.filesDir).withIndex()) {
            val deleted = File(volume, "deleted.mp4").writeAndStamp(patternBytes(90_000, 10 + index), t0)
            val changing = File(internal, "changing $index.mp4").writeAndStamp(deleted.readBytes(), t0)
            val shared = resolved(deleted)
            assertEquals(shared, resolved(changing))
            info.setAlias(shared, "Holiday")
            assertTrue(deleted.delete())

            changing.writeAndStamp(patternBytes(90_500, 10 + index), t0 + 9_000)
            val changed = resolved(changing)

            assertEquals("$volume", "Holiday", info.observe(changed).first().alias)
            assertEquals("$volume", FileInfo(shared), info.observe(shared).first())
            assertEquals("$volume", null, byPath()[deleted.path])
        }
    }
}
