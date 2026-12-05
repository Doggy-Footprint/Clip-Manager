package com.doggy.clip_manager.core.operation

import android.app.Activity
import android.content.Context
import android.os.Looper
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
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

    @Before
    fun setUp() {
        Robolectric.buildContentProvider(TestConsentContentProvider::class.java).create(TestConsentContentProvider.AUTHORITY)
        val archives = ArchiveRepository()
        operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { System.currentTimeMillis() })
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides registry.owner) {
                FileOperationsContent(operations)
            }
        }
    }

    @After
    fun tearDown() {
        TestConsentContentProvider.reset()
    }

    private fun waitRunningMain(condition: () -> Boolean) = compose.waitUntil(TIMEOUT_MS) {
        shadowOf(Looper.getMainLooper()).idle()
        condition()
    }

    private fun deleteThatAsksForConsent(id: String): Int {
        val uri = TestConsentContentProvider.register(id, "payload".toByteArray())
        operations.delete(listOf(FileOperationSource.Content(uri.toString(), "$id.bin")))
        waitRunningMain { registry.launches.isNotEmpty() }
        val (requestCode, request) = registry.launches.single()
        assertEquals(operations.consentRequest.value, (request as IntentSenderRequest).intentSender)
        return requestCode
    }

    @Test
    fun refusingConsent_keepsTheFileAndSaysItWasRefused() {
        val requestCode = deleteThatAsksForConsent("refused")

        compose.runOnIdle { registry.dispatchResult(requestCode, Activity.RESULT_CANCELED, null) }
        waitRunningMain { operations.consentRequest.value == null && !operations.busy.value }

        assertTrue("a refused delete must leave the file", TestConsentContentProvider.stillPresent("refused"))
        assertEquals("권한 동의가 거부되었습니다", operations.message.value)
    }

    @Test
    fun grantingConsent_deletesTheFile() {
        val requestCode = deleteThatAsksForConsent("granted")

        compose.runOnIdle { registry.dispatchResult(requestCode, Activity.RESULT_OK, null) }

        waitRunningMain { !TestConsentContentProvider.stillPresent("granted") && !operations.busy.value }
    }

    private fun showsTrashedSnackbar() = compose.onAllNodesWithText("1개 항목을 휴지통으로 옮겼습니다").fetchSemanticsNodes().isNotEmpty()

    @Test
    fun deleteOfferingShellUndo_showsTheUndoOverTheApp_andUndoPutsTheFileBack() {
        val file = File(tempFolder.newFolder("viewer"), "clip.mp4").apply { writeText("clip") }

        operations.deleteOfferingShellUndo(listOf(FileOperationSource.Local(file)))
        waitRunningMain { showsTrashedSnackbar() }
        assertTrue(operations.undoableTrash.value.isEmpty())

        compose.onNodeWithText("실행 취소").performClick()
        waitRunningMain { file.exists() && !operations.busy.value }

        assertEquals("clip", file.readText())
    }

    @Test
    fun shellUndo_isTakenWhenItShows_soNoScreenOffersItAgainLater() {
        val file = tempFolder.newFile("photo.jpg")

        operations.deleteOfferingShellUndo(listOf(FileOperationSource.Local(file)))
        waitRunningMain { showsTrashedSnackbar() }

        assertTrue(operations.shellUndoableTrash.value.isEmpty())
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
