package com.doggy.clip_manager.feature.browser

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class BrowserScreenRouteNamingTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun awaitUntil(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            check(System.currentTimeMillis() <= deadline) { "condition not met within ${timeoutMs}ms" }
            Thread.sleep(5)
        }
    }

    private fun showRoute(dir: File) {
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE)
        val archives = ArchiveRepository()
        val browserViewModel = BrowserViewModel(TestDirFileRepository(dir), archives, InMemoryListingOptionsStore(), InMemoryBookmarkStore())
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            BrowserScreenRoute(navigator = RecordingNavigator(), viewModel = browserViewModel, operations = operations)
        }
        composeTestRule.waitForIdle()
    }

    private fun shows(text: String): Boolean =
        composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun openRename(name: String) {
        composeTestRule.onNodeWithContentDescription("$name 메뉴").performClick()
        composeTestRule.onNodeWithText("이름 바꾸기").performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun rename_fromItemMenu_renamesTheFileAndRelistsIt() {
        val dir = tempFolder.newFolder("rename-root")
        val original = File(dir, "a.mp4").apply { writeText("clip") }
        showRoute(dir)

        openRename("a.mp4")
        composeTestRule.onNodeWithTag("nameField").performTextReplacement("renamed.mp4")
        composeTestRule.onNodeWithText("확인").performClick()

        awaitUntil { File(dir, "renamed.mp4").exists() }
        composeTestRule.waitForIdle()
        assertFalse(original.exists())
        assertEquals("clip", File(dir, "renamed.mp4").readText())
        composeTestRule.onNodeWithText("renamed.mp4").assertExists()
        composeTestRule.onNodeWithText("a.mp4").assertDoesNotExist()
        composeTestRule.onNodeWithTag("nameField").assertDoesNotExist()
    }

    @Test
    fun rename_toATakenName_keepsTheDialogOpenWithTheReason() {
        val dir = tempFolder.newFolder("rename-taken")
        File(dir, "a.mp4").writeText("a")
        File(dir, "b.mp4").writeText("b")
        showRoute(dir)

        openRename("a.mp4")
        composeTestRule.onNodeWithTag("nameField").performTextReplacement("b.mp4")
        composeTestRule.onNodeWithText("확인").performClick()

        composeTestRule.waitUntil(5_000) {
            shows("같은 이름의 항목이 이미 있습니다")
        }
        composeTestRule.onNodeWithTag("nameField").assertExists()
        assertTrue(File(dir, "a.mp4").exists())
        assertEquals("b", File(dir, "b.mp4").readText())
    }

    @Test
    fun rename_withASlash_showsTheReason() {
        val dir = tempFolder.newFolder("rename-slash")
        File(dir, "a.mp4").writeText("a")
        showRoute(dir)

        openRename("a.mp4")
        composeTestRule.onNodeWithTag("nameField").performTextReplacement("x/y.mp4")
        composeTestRule.onNodeWithText("확인").performClick()

        composeTestRule.waitUntil(5_000) {
            shows("이름에 / 를 쓸 수 없습니다")
        }
        assertTrue(File(dir, "a.mp4").exists())
    }

    @Test
    fun newFolder_fromMoreMenu_createsItAndListsIt() {
        val dir = tempFolder.newFolder("new-folder-root")
        File(dir, "a.mp4").writeText("a")
        showRoute(dir)

        composeTestRule.onNodeWithContentDescription("더보기").performClick()
        composeTestRule.onNodeWithText("새 폴더").performClick()
        composeTestRule.onNodeWithTag("nameField").performTextReplacement("Trips")
        composeTestRule.onNodeWithText("확인").performClick()

        awaitUntil { File(dir, "Trips").isDirectory }
        composeTestRule.waitUntil(5_000) { shows("Trips") }
        composeTestRule.onNodeWithTag("nameField").assertDoesNotExist()
    }

    @Test
    fun newFolder_withAnEmptyName_showsTheReason() {
        val dir = tempFolder.newFolder("new-folder-empty")
        showRoute(dir)

        composeTestRule.onNodeWithContentDescription("더보기").performClick()
        composeTestRule.onNodeWithText("새 폴더").performClick()
        composeTestRule.onNodeWithText("확인").performClick()

        composeTestRule.waitUntil(5_000) { shows("이름을 입력하세요") }
        assertEquals(0, dir.list()?.size)
    }
}
