package com.doggy.clip_manager.feature.browser

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class BrowserScreenRouteBackTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val navigator = RecordingNavigator()
    private var browserShown by mutableStateOf(true)
    private lateinit var operations: OperationViewModel

    private fun showRoute(dir: File) {
        Shadows.shadowOf(composeTestRule.activity.application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val context = composeTestRule.activity
        val archives = ArchiveRepository()
        val browserViewModel = BrowserViewModel(TestDirFileRepository(dir), archives, InMemoryListingOptionsStore(), TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles)
        operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            if (navigator.openState.video != null) BackHandler { navigator.closeVideo() }
            if (navigator.openState.overlay != null) BackHandler { navigator.closeOverlay() }
            if (browserShown) BrowserScreenRoute(navigator = navigator, viewModel = browserViewModel, operations = operations)
        }
        composeTestRule.waitForIdle()
    }

    private fun shows(text: String): Boolean = composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun tap(text: String) {
        composeTestRule.waitRunningMain(5_000) { shows(text) }
        composeTestRule.onNodeWithText(text).performClick()
        composeTestRule.waitForIdle()
    }

    private fun longPress(text: String) {
        composeTestRule.waitRunningMain(5_000) { shows(text) }
        composeTestRule.onNodeWithText(text).performTouchInput { longClick() }
        composeTestRule.waitForIdle()
    }

    private fun pressBack() {
        composeTestRule.runOnUiThread { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()
    }

    @Test
    fun back_afterTheBrowserReturnsUnderAnOpenViewer_closesTheViewerAndStaysInTheFolder() {
        val dir = tempFolder.newFolder("back-root")
        File(dir, "inner").mkdir()
        File(dir, "inner/notes.txt").writeText("n")
        showRoute(dir)
        tap("inner")
        tap("notes.txt")
        browserShown = false
        composeTestRule.waitForIdle()
        browserShown = true
        composeTestRule.waitForIdle()

        pressBack()

        assertEquals(null, navigator.openState.overlay)
        composeTestRule.waitRunningMain(5_000) { shows("notes.txt") }

        pressBack()

        composeTestRule.waitRunningMain(5_000) { shows("inner") && !shows("notes.txt") }
    }

    @Test
    fun back_afterTheBrowserReturnsUnderAnOpenVideo_closesTheVideoAndStaysInTheFolder() {
        val dir = tempFolder.newFolder("back-root")
        File(dir, "inner").mkdir()
        File(dir, "inner/clip.mp4").writeBytes(ByteArray(16))
        showRoute(dir)
        tap("inner")
        tap("clip.mp4")
        assertEquals(File(dir, "inner/clip.mp4").path, navigator.openState.video)
        browserShown = false
        composeTestRule.waitForIdle()
        browserShown = true
        composeTestRule.waitForIdle()

        pressBack()

        assertEquals(null, navigator.openState.video)
        composeTestRule.waitRunningMain(5_000) { shows("clip.mp4") }

        pressBack()

        composeTestRule.waitRunningMain(5_000) { shows("inner") && !shows("clip.mp4") }
    }

    @Test
    fun back_inASubfolderWhileSelecting_endsTheSelectionAndStaysInTheFolder() {
        val dir = tempFolder.newFolder("back-root")
        File(dir, "inner").mkdir()
        File(dir, "inner/a.txt").writeText("a")
        File(dir, "inner/b.txt").writeText("b")
        showRoute(dir)
        tap("inner")
        longPress("a.txt")
        composeTestRule.waitRunningMain(5_000) { shows("선택 해제 (1)") }

        pressBack()

        assertFalse(operations.selectionMode.value)
        assertEquals(emptyList<Any>(), operations.selected.value)
        assertEquals(true, shows("a.txt") && shows("b.txt"))
    }

    @Test
    fun back_atTheRootWhileSelecting_endsTheSelectionInsteadOfLeavingTheApp() {
        val dir = tempFolder.newFolder("back-root")
        File(dir, "a.txt").writeText("a")
        showRoute(dir)
        longPress("a.txt")
        composeTestRule.waitRunningMain(5_000) { shows("선택 해제 (1)") }

        pressBack()

        assertFalse(operations.selectionMode.value)
        assertFalse(composeTestRule.activity.isFinishing)
    }
}
