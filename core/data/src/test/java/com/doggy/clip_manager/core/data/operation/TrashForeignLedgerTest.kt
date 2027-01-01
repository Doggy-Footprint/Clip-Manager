package com.doggy.clip_manager.core.data.operation

import android.content.Context
import android.os.Environment
import android.os.Process
import android.os.storage.StorageManager
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.StorageVolumeBuilder

private const val LONG_AFTER = 30L * 24 * 60 * 60 * 1000

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrashForeignLedgerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private var now = LONG_AFTER
    private val repository by lazy { TrashRepository(context, ArchiveRepository()) { now } }
    private val storage: File get() = Environment.getExternalStorageDirectory().apply { mkdirs() }
    private lateinit var card: File
    private val cardTrash: File get() = File(card, ".clip_trash").apply { mkdirs() }
    private val internalTrash: File get() = File(storage, ".clip_trash").apply { mkdirs() }

    @Before
    fun mountCard() {
        card = tempFolder.newFolder("1A2B-3C4D")
        val volume = StorageVolumeBuilder("public:179,1", card, "SD 카드", Process.myUserHandle(), Environment.MEDIA_MOUNTED)
            .setIsPrimary(false)
            .setIsRemovable(true)
            .build()
        shadowOf(context.getSystemService(StorageManager::class.java)).addStorageVolume(volume)
    }

    private fun File.pathFrom(trash: File): String = canonicalFile.toRelativeString(trash.canonicalFile)

    private fun row(id: String, parent: File = card, archive: File? = null, deletedAt: Long = now, name: String = "holiday.jpg") = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("originalParent", parent.path)
        .put("archiveOrigin", archive?.path.orEmpty())
        .put("deletedAtMillis", deletedAt)

    private fun writeLedger(trash: File, vararg rows: JSONObject) {
        File(trash, "metadata.json").writeText(JSONArray(rows.toList()).toString())
        File(trash, "expiry-start").writeText("0")
    }

    private fun privateFile() = File(context.filesDir, "private.db").apply { writeText("labels") }

    @Test
    fun list_withExpiredCardRowsThatPointOutsideItsTrash_deletesNothingThere() = runTest {
        val photo = File(storage, "DCIM/Camera/photo.jpg").apply {
            parentFile?.mkdirs()
            writeText("family")
        }
        val onCard = File(card, "music.mp3").apply { writeText("song") }
        val outside = listOf(File(storage, "DCIM").pathFrom(cardTrash), photo.absolutePath, "..", ".", "", "x/../../music.mp3")
        writeLedger(cardTrash, *outside.map { row(it, deletedAt = 0L) }.toTypedArray())

        assertEquals(emptyList<TrashEntry>(), repository.list())

        assertEquals("family", photo.readText())
        assertEquals("song", onCard.readText())
    }

    @Test
    fun restore_ofACardRowThatNamesAPrivateFile_keepsTheFileInTheApp() = runTest {
        val secret = privateFile()
        val id = secret.pathFrom(cardTrash)
        writeLedger(cardTrash, row(id))

        assertTrue(repository.restore(id).isFailure)

        assertEquals("labels", secret.readText())
        assertFalse(File(card, "holiday.jpg").exists())
    }

    @Test
    fun restore_ofACardItemToAFolderOffTheCard_isRefused_andTheItemStays() = runTest {
        File(cardTrash, "payload").writeText("planted")
        val off = listOf(row("payload", parent = context.filesDir), row("payload", archive = File(context.filesDir, "a.zip")), row("payload", parent = storage))

        off.forEach { row ->
            writeLedger(cardTrash, row)

            assertEquals("이 폴더로는 복원할 수 없습니다", repository.restore("payload").exceptionOrNull()?.message)
        }

        assertEquals("planted", File(cardTrash, "payload").readText())
        assertFalse(File(context.filesDir, "holiday.jpg").exists())
        assertFalse(File(storage, "holiday.jpg").exists())
    }

    @Test
    fun restore_ofAnInternalItemIntoThePrivateFolder_isRefused() = runTest {
        File(internalTrash, "payload").writeText("planted")
        val detour = File(storage, context.dataDir.pathFrom(storage) + "/databases")

        listOf(context.dataDir, File(context.filesDir, "new"), detour, File("/data/data/${context.packageName}")).forEach { parent ->
            writeLedger(internalTrash, row("payload", parent = parent))

            assertTrue("restored into $parent", repository.restore("payload").isFailure)
        }

        assertEquals("planted", File(internalTrash, "payload").readText())
        assertFalse(File(context.dataDir, "databases/holiday.jpg").exists())
    }

    @Test
    fun restore_ofACardItemWhoseNameIsAPath_staysInItsFolder() = runTest {
        File(cardTrash, "payload").writeText("bytes")
        writeLedger(cardTrash, row("payload", name = "../../escape.jpg"))

        val restored = repository.restore("payload").getOrThrow()

        assertEquals(card.canonicalFile, restored.canonicalFile.parentFile)
    }

    @Test
    fun list_withRowsOfAnUnknownShape_showsTheFilesOfTheCard_whichGoBackToItsDownloadFolder() = runTest {
        File(cardTrash, "payload").writeText("bytes")
        writeLedger(cardTrash, JSONObject(), JSONObject().put("id", 5))

        assertEquals(listOf("payload"), repository.list().map { it.name })
        assertEquals(File(card, "Download/payload"), repository.restore("payload").getOrThrow())
    }

    @Test
    fun deleteForever_ofTheLedgerItself_isNotPossible() = runTest {
        File(cardTrash, "payload").writeText("bytes")
        writeLedger(cardTrash, row("payload"), row("METADATA.json"))

        repository.list()

        assertEquals(0, repository.deleteForever(setOf("metadata.json", "METADATA.json")).getOrThrow())
        assertEquals(listOf("payload"), repository.list().map { it.id })
    }
}
