package com.doggy.clip_manager.feature.browser

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class BrowserScreenRouteRecreateTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var browserViewModel: BrowserViewModel
    private lateinit var operations: OperationViewModel

    @Before
    fun createViewModels() {
        val root = tempFolder.newFolder("recreate-root")
        File(root, "a.txt").writeText("a")
        File(root, "b.txt").writeText("b")
        Shadows.shadowOf(composeTestRule.activity.application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val context = composeTestRule.activity
        val archives = ArchiveRepository()
        browserViewModel = BrowserViewModel(TestDirFileRepository(root), archives, InMemoryListingOptionsStore(), TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles)
        operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
    }

    private fun shows(text: String): Boolean = composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun showRouteThatCanBeRecreated(): StateRestorationTester {
        val restoration = StateRestorationTester(composeTestRule)
        restoration.setContent {
            BrowserScreenRoute(navigator = RecordingNavigator(), viewModel = browserViewModel, operations = operations)
        }
        composeTestRule.waitRunningMain(5_000) { shows("a.txt") && shows("b.txt") }
        return restoration
    }

    private fun selectBoth() {
        composeTestRule.onNodeWithText("a.txt").performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("b.txt").performClick()
        composeTestRule.waitRunningMain(5_000) { shows("선택 해제 (2)") }
    }

    @Test
    fun recreate_keepsTheSelection() {
        val restoration = showRouteThatCanBeRecreated()
        selectBoth()

        restoration.emulateSavedInstanceStateRestore()

        composeTestRule.waitRunningMain(5_000) { shows("a.txt") }
        composeTestRule.waitForIdle()
        assertEquals(2, operations.selected.value.size)
        composeTestRule.onNodeWithText("선택 해제 (2)").assertExists()
    }

    @Test
    fun recreate_keepsTheRenameDialogAndWhatWasTyped() {
        val restoration = showRouteThatCanBeRecreated()
        composeTestRule.onNodeWithContentDescription("a.txt 메뉴").performClick()
        composeTestRule.onNodeWithText("이름 바꾸기").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nameField").performTextReplacement("typed.txt")

        restoration.emulateSavedInstanceStateRestore()

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nameField").assert(hasText("typed.txt"))
    }

    @Test
    fun leavingTheScreen_stillDropsTheSelection() {
        val shown = mutableStateOf(true)
        composeTestRule.setContent {
            if (shown.value) BrowserScreenRoute(navigator = RecordingNavigator(), viewModel = browserViewModel, operations = operations)
        }
        composeTestRule.waitRunningMain(5_000) { shows("a.txt") && shows("b.txt") }
        selectBoth()

        composeTestRule.runOnIdle { shown.value = false }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { shown.value = true }

        composeTestRule.waitRunningMain(5_000) { shows("a.txt") }
        composeTestRule.waitForIdle()
        assertEquals(0, operations.selected.value.size)
    }
}
