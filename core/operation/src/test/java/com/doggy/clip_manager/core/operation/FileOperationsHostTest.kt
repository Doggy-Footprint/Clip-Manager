package com.doggy.clip_manager.core.operation

import android.app.Activity
import android.content.Context
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.StateRestorationTester
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FileOperationsHostTest {

    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val registry = RecordingRegistry()
    private lateinit var operations: OperationViewModel
    private val holdNextTrash = AtomicBoolean(false)
    private val trashHeld = CountDownLatch(1)
    private val trashGoesOn = CountDownLatch(1)

    @Before
    fun setUp() {
        Robolectric.buildContentProvider(TestConsentContentProvider::class.java).create(TestConsentContentProvider.AUTHORITY)
        val archives = ArchiveRepository()
        val trash = TrashRepository(context, archives) {
            if (holdNextTrash.getAndSet(false)) {
                trashHeld.countDown()
                trashGoesOn.await(TIMEOUT_MS, TimeUnit.MILLISECONDS)
            }
            System.currentTimeMillis()
        }
        operations = OperationViewModel(FileOperationRepository(context, archives), trash)
    }

    @After
    fun tearDown() {
        trashGoesOn.countDown()
        TestConsentContentProvider.reset()
    }

    @Composable
    private fun Host() {
        CompositionLocalProvider(LocalActivityResultRegistryOwner provides registry.owner) {
            FileOperationsContent(operations)
        }
    }

    private fun showHost() = compose.setContent { Host() }

    private fun deleteThatAsksForConsent(id: String): Int {
        showHost()
        val uri = TestConsentContentProvider.register(id, "payload".toByteArray())
        operations.delete(listOf(FileOperationSource.Content(uri.toString(), "$id.bin")))
        compose.waitRunningMain(TIMEOUT_MS) { registry.launches.isNotEmpty() }
        val (requestCode, request) = registry.launches.single()
        assertEquals(operations.consentRequest.value, (request as IntentSenderRequest).intentSender)
        return requestCode
    }

    @Test
    fun refusingConsent_keepsTheFileAndSaysItWasRefused() {
        val requestCode = deleteThatAsksForConsent("refused")

        compose.runOnIdle { registry.dispatchResult(requestCode, Activity.RESULT_CANCELED, null) }
        compose.waitRunningMain(TIMEOUT_MS) { operations.consentRequest.value == null && !operations.busy.value }

        assertTrue("a refused delete must leave the file", TestConsentContentProvider.stillPresent("refused"))
        assertEquals("권한 동의가 거부되었습니다", operations.message.value)
    }

    @Test
    fun grantingConsent_deletesTheFile() {
        val requestCode = deleteThatAsksForConsent("granted")

        compose.runOnIdle { registry.dispatchResult(requestCode, Activity.RESULT_OK, null) }

        compose.waitRunningMain(TIMEOUT_MS) { !TestConsentContentProvider.stillPresent("granted") && !operations.busy.value }
    }

    private fun showsTrashedSnackbar() = compose.onAllNodesWithText("1개 항목을 휴지통으로 옮겼습니다. 7일 동안 보관합니다").fetchSemanticsNodes().isNotEmpty()

    @Test
    fun deleteOfferingShellUndo_showsTheUndoOverTheApp_andUndoPutsTheFileBack() {
        showHost()
        val file = File(tempFolder.newFolder("viewer"), "clip.mp4").apply { writeText("clip") }

        operations.deleteOfferingShellUndo(listOf(FileOperationSource.Local(file)))
        compose.waitRunningMain(TIMEOUT_MS) { showsTrashedSnackbar() }
        assertTrue(operations.undoableTrash.value.isEmpty())

        compose.onNodeWithText("실행 취소").performClick()
        compose.waitRunningMain(TIMEOUT_MS) { file.exists() && !operations.busy.value }

        assertEquals("clip", file.readText())
        assertTrue(operations.shellUndoableTrash.value.isEmpty())
    }

    @Test
    fun shellUndo_isTakenOnceItsSnackbarCloses_soNoScreenOffersItAgainLater() {
        showHost()
        val file = tempFolder.newFile("photo.jpg")

        operations.deleteOfferingShellUndo(listOf(FileOperationSource.Local(file)))
        compose.waitRunningMain(TIMEOUT_MS) { showsTrashedSnackbar() }
        compose.mainClock.advanceTimeBy(UNDO_WINDOW_MS + 1_000)
        compose.waitRunningMain(TIMEOUT_MS) { !showsTrashedSnackbar() }

        assertTrue(operations.shellUndoableTrash.value.isEmpty())
    }

    @Test
    fun shellUndo_showsAgain_whenTheActivityIsRecreatedWhileItShows() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { Host() }
        val file = File(tempFolder.newFolder("viewer"), "clip.mp4").apply { writeText("clip") }

        operations.deleteOfferingShellUndo(listOf(FileOperationSource.Local(file)))
        compose.waitRunningMain(TIMEOUT_MS) { showsTrashedSnackbar() }
        restoration.emulateSavedInstanceStateRestore()
        compose.waitRunningMain(TIMEOUT_MS) { showsTrashedSnackbar() }

        compose.onNodeWithText("실행 취소").performClick()
        compose.waitRunningMain(TIMEOUT_MS) { file.exists() && !operations.busy.value }
        assertEquals("clip", file.readText())
    }

    @Test
    fun shellMessage_showsOverTheApp() {
        showHost()
        val (held, viewed) = listOf("held.jpg", "viewed.mp4").map { tempFolder.newFile(it) }
        holdNextTrash.set(true)
        operations.delete(listOf(FileOperationSource.Local(held)))
        compose.waitRunningMain(TIMEOUT_MS) { trashHeld.count == 0L }

        operations.deleteOfferingShellUndo(listOf(FileOperationSource.Local(viewed)))

        compose.waitRunningMain(TIMEOUT_MS) { compose.onAllNodesWithText("다른 작업이 끝난 뒤에 다시 하세요").fetchSemanticsNodes().isNotEmpty() }
        trashGoesOn.countDown()
        compose.waitRunningMain(TIMEOUT_MS) { !operations.busy.value }
        assertTrue(viewed.exists())
    }

    private fun extractedZip(): File {
        val archive = File(tempFolder.newFolder("zips"), "trip.zip")
        ZipOutputStream(archive.outputStream()).use { out ->
            out.putNextEntry(ZipEntry("a.txt"))
            out.write("a".toByteArray())
        }
        operations.extract(archive)
        compose.waitRunningMain(TIMEOUT_MS) { operations.extracted.value != null && !operations.busy.value }
        return archive
    }

    @Test
    fun extraction_offersToDeleteTheArchive_andUndoPutsItBack() {
        showHost()
        val archive = extractedZip()
        compose.waitRunningMain(TIMEOUT_MS) { shows("압축을 풀었습니다") }

        compose.onNodeWithText("원본 삭제").performClick()
        compose.waitRunningMain(TIMEOUT_MS) { showsTrashedSnackbar() }
        assertFalse(archive.exists())
        assertEquals("a", File(archive.parentFile, "trip/a.txt").readText())

        compose.onNodeWithText("실행 취소").performClick()
        compose.waitRunningMain(TIMEOUT_MS) { archive.exists() && !operations.busy.value }
    }

    @Test
    fun extraction_keepsTheArchive_whenTheOfferClosesByItself() {
        showHost()
        val archive = extractedZip()
        compose.waitRunningMain(TIMEOUT_MS) { shows("압축을 풀었습니다") }

        compose.mainClock.advanceTimeBy(UNDO_WINDOW_MS + 1_000)
        compose.waitRunningMain(TIMEOUT_MS) { !shows("압축을 풀었습니다") }

        assertNull(operations.extracted.value)
        assertTrue(archive.exists())
    }

    @Test
    fun extraction_ofAnArchiveThatIsGoneByNow_offersNothing() {
        extractedZip().delete()

        showHost()
        compose.waitRunningMain(TIMEOUT_MS) { operations.extracted.value == null }

        assertFalse(shows("원본 삭제"))
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun filesChangedOutsideTheTab_reloadsTheListsAndShowsTheMessageOnce() {
        showHost()
        val tick = operations.refreshTick.value

        operations.filesChanged("파일 3개의 이름을 바꿨습니다")
        compose.waitRunningMain(TIMEOUT_MS) { shows("파일 3개의 이름을 바꿨습니다") }
        compose.mainClock.advanceTimeBy(UNDO_WINDOW_MS)
        compose.waitRunningMain(TIMEOUT_MS) { !shows("파일 3개의 이름을 바꿨습니다") }

        assertEquals(tick + 1, operations.refreshTick.value)
        assertEquals(null to null, operations.shellMessage.value to operations.message.value)
    }

    @Test
    fun filesChangedWithoutAMessage_reloadsTheListsSilently() {
        val tick = operations.refreshTick.value

        operations.filesChanged()

        assertEquals(tick + 1, operations.refreshTick.value)
        assertEquals(null to null, operations.shellMessage.value to operations.message.value)
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}

private class RecordingRegistry : ActivityResultRegistry() {
    val launches = mutableListOf<Pair<Int, Any?>>()

    val owner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry = this@RecordingRegistry
    }

    override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
        launches += requestCode to input
    }
}
