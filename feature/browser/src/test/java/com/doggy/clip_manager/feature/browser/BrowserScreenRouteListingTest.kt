package com.doggy.clip_manager.feature.browser

import android.Manifest
import android.app.Application
import android.content.Context
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.ListingOptions
import com.doggy.clip_manager.core.data.SortKey
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class BrowserScreenRouteListingTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val store = InMemoryListingOptionsStore()

    private fun showRoute(dir: File) {
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val archives = ArchiveRepository()
        val browserViewModel = BrowserViewModel(TestDirFileRepository(dir), archives, store, TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles)
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            BrowserScreenRoute(navigator = RecordingNavigator(), viewModel = browserViewModel, operations = operations)
        }
        composeTestRule.waitForIdle()
    }

    private fun shows(text: String): Boolean = composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun sortMenu_choosingSizeDescending_updatesTheButtonAndSavesIt() {
        val dir = tempFolder.newFolder("sort-root")
        File(dir, "a.bin").writeBytes(ByteArray(1))
        showRoute(dir)

        composeTestRule.onNodeWithText("이름 ↑").performClick()
        composeTestRule.onNodeWithText("크기").performClick()
        composeTestRule.onNodeWithText("크기 ↑").performClick()
        composeTestRule.onNodeWithText("내림차순").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("크기 ↓").assertExists()
        assertEquals(ListingOptions(sort = SortKey.SIZE, descending = true), store.stored)
    }

    @Test
    fun moreMenu_showHidden_revealsDotFiles() {
        val dir = tempFolder.newFolder("hidden-root")
        File(dir, ".secret").writeText("s")
        File(dir, "plain.txt").writeText("p")
        showRoute(dir)
        composeTestRule.waitRunningMain(5_000) { shows("plain.txt") }
        composeTestRule.onNodeWithText(".secret").assertDoesNotExist()

        composeTestRule.onNodeWithContentDescription("더보기").performClick()
        composeTestRule.onNodeWithText("숨김 파일 표시").performClick()

        composeTestRule.waitRunningMain(5_000) { shows(".secret") }
        assertEquals(true, store.stored.showHidden)
    }
}
