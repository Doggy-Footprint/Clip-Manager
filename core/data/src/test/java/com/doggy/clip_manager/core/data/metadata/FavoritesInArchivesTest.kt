package com.doggy.clip_manager.core.data.metadata

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.backup.MetadataImport
import com.doggy.clip_manager.core.data.operation.ArchiveFixtures
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.OperationDestination
import com.doggy.clip_manager.core.data.operation.TrashOutcome
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.data.repository.FileInfoRepository
import com.doggy.clip_manager.core.database.ClipDatabase
import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.FileStamp
import com.doggy.clip_manager.core.model.MediaKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

private const val WRITTEN_AT_MS = 1_700_000_000_000L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FavoritesInArchivesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()
    private lateinit var db: ClipDatabase
    private lateinit var info: FileInfoRepository

    @Before
    fun setUp() {
        db = newInMemoryDatabase()
        info = db.fileInfoRepository()
    }

    @After
    fun tearDown() = db.close()

    private fun archive(name: String, seed: Int = 1): File =
        File(tmp.root, name).apply { parentFile?.mkdirs() }.writeAndStamp(patternBytes(70_000, seed), WRITTEN_AT_MS)

    private suspend fun FileInfoRepository.keep(archive: File, path: String, key: String) {
        rememberInArchive(FileOperationSource.Archived(archive, path), key)
        setFavorite(listOf(key), MediaKind.AUDIO, true)
    }

    private suspend fun FileInfoRepository.places(): Map<Pair<String, String>, String> =
        observeFavoritesInArchives().first().entries.associate { (entry, info) -> (entry.archive.path to entry.path) to info.fingerprint }

    @Test
    fun favorite_isListedWithItsArchiveItsPathAndAllThatIsStoredForItsContent() = runTest {
        val work = archive("work.zip")
        info.keep(work, "/disc 1/01.mp3", "k1")
        info.rememberInArchive(FileOperationSource.Archived(work, "disc 1/02.mp3"), "k2")
        info.setAlias("k1", "Opening")
        info.setCover("k1", "/covers/1.jpg")

        assertEquals(
            mapOf(FileOperationSource.Archived(work, "disc 1/01.mp3") to FileInfo("k1", favorite = true, alias = "Opening", coverPath = "/covers/1.jpg")),
            info.observeFavoritesInArchives().first(),
        )

        info.setFavorite(listOf("k1"), MediaKind.AUDIO, false)
        assertEquals(emptyMap<Any, Any>(), info.places())
    }

    @Test
    fun sameContentInTwoArchives_isListedInBoth() = runTest {
        val first = archive("a.zip", seed = 1)
        val second = archive("b.zip", seed = 2)
        info.keep(first, "01.mp3", "k1")
        info.rememberInArchive(FileOperationSource.Archived(second, "bonus/01.mp3"), "k1")

        assertEquals(mapOf((first.path to "01.mp3") to "k1", (second.path to "bonus/01.mp3") to "k1"), info.places())
    }

    @Test
    fun otherContentAtTheSamePlace_takesThePlaceOver() = runTest {
        val work = archive("work.zip")
        info.keep(work, "01.mp3", "k1")

        info.rememberInArchive(FileOperationSource.Archived(work, "01.mp3"), "k2")

        assertEquals(emptyMap<Any, Any>(), info.places())
        info.setFavorite(listOf("k2"), MediaKind.AUDIO, true)
        assertEquals(mapOf((work.path to "01.mp3") to "k2"), info.places())
    }

    @Test
    fun archiveMovedInTheApp_isListedAtItsNewPath() = runTest {
        val work = archive("voice/work.zip")
        info.keep(work, "01.mp3", "k1")
        val moved = File(tmp.root, "kept/work.zip")
        assertTrue(work.parentFile!!.renameTo(moved.parentFile!!))

        db.identityRepository().onMoved(work.parent!!, moved.parent!!)

        assertEquals(mapOf((moved.path to "01.mp3") to "k1"), info.places())
    }

    @Test
    fun archiveMovedByAnotherApp_isListedAtItsNewPathOnceItIsFound() = runTest {
        val work = archive("work.zip")
        info.keep(work, "01.mp3", "k1")
        val moved = File(tmp.root, "renamed.zip")
        assertTrue(work.renameTo(moved))

        info.reconcile(listOf(FileStamp(moved.path, moved.length(), moved.lastModified())))

        assertEquals(mapOf((moved.path to "01.mp3") to "k1"), info.places())
    }

    @Test
    fun archiveThatWasRewritten_keepsItsPlaces() = runTest {
        val work = archive("work.zip")
        info.keep(work, "01.mp3", "k1")
        work.writeAndStamp(patternBytes(80_000, 9), WRITTEN_AT_MS + 9_000)

        info.rememberInArchive(FileOperationSource.Archived(work, "02.mp3"), "k2")
        info.setFavorite(listOf("k2"), MediaKind.AUDIO, true)

        assertEquals(mapOf((work.path to "01.mp3") to "k1", (work.path to "02.mp3") to "k2"), info.places())
    }

    private suspend fun assertFoundUnderANewNameAfter(edit: suspend (File) -> Unit) {
        val work = ArchiveFixtures.buildZip(File(tmp.root, "work.zip"), mapOf("01.mp3" to patternBytes(9_000, 1), "02.mp3" to patternBytes(8_000, 2)))
        info.keep(work, "01.mp3", "k1")
        edit(work)
        val renamed = File(tmp.root, "renamed.zip")
        assertTrue(work.renameTo(renamed))

        info.reconcile(listOf(FileStamp(renamed.path, renamed.length(), renamed.lastModified())))

        assertEquals(mapOf((renamed.path to "01.mp3") to "k1"), info.places())
    }

    @Test
    fun archiveATrackWasDeletedFrom_isFoundWhenAnotherAppRenamesIt() = runTest {
        assertFoundUnderANewNameAfter { work ->
            val trash = TrashRepository(context, archives, db.identityRepository()) { 0L }
            assertTrue(trash.delete(listOf(FileOperationSource.Archived(work, "02.mp3"))).single() is TrashOutcome.Trashed)
        }
    }

    @Test
    fun archiveATrackWasMovedOutOf_isFoundWhenAnotherAppRenamesIt() = runTest {
        assertFoundUnderANewNameAfter { work ->
            val files = FileOperationRepository(context, archives, db.identityRepository())
            val out = OperationDestination.Directory(tmp.newFolder("out"))
            assertTrue(files.copyOrMove(listOf(FileOperationSource.Archived(work, "02.mp3")), out, move = true).single().succeeded)
        }
    }

    @Test
    fun archiveATrackWasAddedTo_isFoundWhenAnotherAppRenamesIt() = runTest {
        assertFoundUnderANewNameAfter { work ->
            val files = FileOperationRepository(context, archives, db.identityRepository())
            val added = FileOperationSource.Local(tmp.newFile("03.mp3").apply { writeBytes(patternBytes(7_000, 3)) })
            assertTrue(files.copyOrMove(listOf(added), OperationDestination.ArchiveDirectory(work, "")).single().succeeded)
        }
    }

    @Test
    fun archiveThatCanNotBeRead_isNotRemembered() = runTest {
        info.keep(File(tmp.root, "gone.zip"), "01.mp3", "k1")

        assertEquals(emptyMap<Any, Any>(), info.places())
    }

    @Test
    fun backup_bringsThePlaceBackOnAnotherPhoneOnceTheArchiveIsFound() = runTest {
        val work = archive("work.zip")
        info.keep(work, "01.mp3", "k1")
        info.rememberInArchive(FileOperationSource.Archived(work, "02 private.mp3"), "k2")
        val json = db.metadataBackup().export()
        assertTrue("only favorites are written down", "02 private.mp3" !in json)
        val other = newInMemoryDatabase()
        try {
            val restored = other.fileInfoRepository()
            other.metadataBackup().import(json)
            assertEquals(emptyMap<Any, Any>(), restored.places())
            val copied = archive("new phone/work.zip")

            restored.reconcile(listOf(FileStamp(copied.path, copied.length(), copied.lastModified())))

            assertEquals(mapOf((copied.path to "01.mp3") to "k1"), restored.places())
        } finally {
            other.close()
        }
    }

    @Test
    fun backupWrittenBeforePlacesWereKept_isStillRead() = runTest {
        info.setFavorite(listOf("k1"), MediaKind.AUDIO, true)
        val earlier = JSONObject(db.metadataBackup().export()).apply { remove("archiveEntries") }.toString()
        val other = newInMemoryDatabase()
        try {
            assertEquals(MetadataImport.Merged, other.metadataBackup().import(earlier))
            assertTrue(other.metadataRepository().observeFavorite("k1").first())
        } finally {
            other.close()
        }
    }
}
