package com.doggy.clip_manager.feature.browser

import android.Manifest
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.IntentCompat
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class BrowserScreenRouteHandoffTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val navigator = RecordingNavigator()

    private lateinit var dir: File

    @Before
    fun showRoute() {
        dir = tempFolder.newFolder("handoff-root")
        File(dir, "album").mkdir()
        File(dir, "notes.txt").writeText("n")
        File(dir, "unknown.xyz").writeText("u")
        ZipOutputStream(File(dir, "bundle.zip").outputStream()).use { zip ->
            listOf("page.txt" to "p", "data.bin" to "d", "inner.zip" to "i").forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
        shadowOf(app).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val archives = ArchiveRepository()
        val browserViewModel = BrowserViewModel(TestDirFileRepository(dir), archives, InMemoryListingOptionsStore(), TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles)
        val operations = OperationViewModel(FileOperationRepository(app, archives), TrashRepository(app, archives) { 0L })
        composeTestRule.setContent {
            BrowserScreenRoute(navigator = navigator, viewModel = browserViewModel, operations = operations)
        }
        composeTestRule.waitRunningMain(5_000) { shows("notes.txt") }
    }

    private fun shows(text: String): Boolean = composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun tap(text: String) {
        composeTestRule.waitRunningMain(5_000) { shows(text) }
        composeTestRule.onNodeWithText(text).performClick()
        composeTestRule.waitForIdle()
    }

    private fun openMenu(name: String) {
        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodesWithContentDescription("$name 메뉴").fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNodeWithContentDescription("$name 메뉴").performClick()
    }

    private fun choose(name: String, label: String) {
        openMenu(name)
        tap(label)
    }

    private fun handedOff(): Intent {
        composeTestRule.waitRunningMain(5_000) { shadowOf(app).peekNextStartedActivity() != null }
        val chooser = checkNotNull(shadowOf(app).nextStartedActivity)
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        return checkNotNull(IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java))
    }

    private fun Intent.stream(): Uri = checkNotNull(IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java))

    private fun displayName(uri: Uri?): String? =
        uri?.let { app.contentResolver.query(it, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null) }
            ?.use { if (it.moveToFirst()) it.getString(0) else null }

    private fun read(uri: Uri?): String? = uri?.let { app.contentResolver.openInputStream(it) }?.use { it.readBytes().decodeToString() }

    @Test
    fun menu_opensAFileWithAnotherApp() {
        choose("notes.txt", "다른 앱으로 열기")

        val view = handedOff()
        assertEquals(Intent.ACTION_VIEW, view.action)
        assertEquals("notes.txt", displayName(view.data))
    }

    @Test
    fun menu_sharesAFile() {
        choose("notes.txt", "공유")

        val send = handedOff()
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("notes.txt", displayName(send.stream()))
    }

    @Test
    fun menu_leavesOpenWithAndShareOutForAFolder() {
        openMenu("album")

        composeTestRule.onNodeWithText("이름 바꾸기").assertExists()
        composeTestRule.onNodeWithText("다른 앱으로 열기").assertDoesNotExist()
        composeTestRule.onNodeWithText("공유").assertDoesNotExist()
    }

    @Test
    fun menu_sharesAnEntryInsideAnArchive() {
        tap("bundle.zip")

        choose("page.txt", "공유")

        val send = handedOff()
        assertEquals("page.txt", displayName(send.stream()))
        assertEquals("p", read(send.stream()))
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun tap_opensAFileNoViewerHandlesWithAnotherApp() {
        tap("unknown.xyz")

        val view = handedOff()
        assertEquals(Intent.ACTION_VIEW, view.action)
        assertEquals("unknown.xyz", displayName(view.data))
        assertTrue(navigator.opened.isEmpty())
    }

    @Test
    fun tap_opensAnEntryInsideAnArchiveThatNoViewerHandlesWithAnotherApp() {
        tap("bundle.zip")

        tap("data.bin")
        val data = handedOff()
        tap("inner.zip")
        val inner = handedOff()

        assertEquals("d", read(data.data))
        assertEquals("inner.zip", displayName(inner.data))
        assertTrue(navigator.opened.isEmpty())
    }

    @Test
    fun tap_leavesEntriesNoViewerHandlesOutOfTheArchivesOpenQueue() {
        tap("bundle.zip")

        tap("page.txt")

        val page = OpenRequest.File(FileOperationSource.Archived(File(dir, "bundle.zip"), "page.txt"))
        assertEquals(listOf(page), navigator.opened.single().queue)
    }
}
