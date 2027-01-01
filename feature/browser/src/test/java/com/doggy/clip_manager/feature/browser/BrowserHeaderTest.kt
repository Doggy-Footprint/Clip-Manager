package com.doggy.clip_manager.feature.browser

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1184dp-h700dp")
class BrowserHeaderTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val storage = File("/storage/emulated/0")
    private val movies = File(storage, "Movies")
    private val clip = File(movies, "clip.mp4")
    private var paneWidth by mutableStateOf(WIDE)
    private var search by mutableStateOf<FolderSearch?>(null)
    private lateinit var operations: OperationViewModel

    private fun show(dir: File, width: Dp) {
        paneWidth = width
        val context = composeTestRule.activity
        val archives = ArchiveRepository()
        operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            Box(Modifier.requiredWidth(paneWidth)) {
                BrowserScreen(
                    uiState = BrowserUiState.Success(dir, root = storage, entries = listOf(FileEntry(clip, isDirectory = false, isVideo = true))),
                    permissionGranted = true,
                    onRequestPermission = {},
                    onEntryClick = {},
                    onNavigateUp = {},
                    operations = operations,
                    onOptionsChange = {},
                    search = search,
                    onSearchChange = { query -> search = query?.let { FolderSearch(it) } },
                )
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun title(name: String) = composeTestRule.onNode(hasText(name) and !hasClickAction())

    private fun centreY(node: SemanticsNodeInteraction): Float = node.getUnclippedBoundsInRoot().let { (it.top + it.bottom).value / 2 }

    @Test
    fun widePane_theTitleAndTheToolsShareOneRow() {
        show(movies, WIDE)

        val row = centreY(title("Movies"))
        assertEquals(row, centreY(composeTestRule.onNodeWithContentDescription("더보기")), SAME_ROW)
        assertEquals(row, centreY(composeTestRule.onNodeWithText("선택")), SAME_ROW)
    }

    @Test
    fun widePane_selectingKeepsTheTitleBesideTheSelectionTools() {
        show(movies, WIDE)

        composeTestRule.runOnUiThread { operations.beginSelection(FileOperationSource.Local(clip)) }
        composeTestRule.waitForIdle()

        title("Movies").assertIsDisplayed()
        assertEquals(centreY(title("Movies")), centreY(composeTestRule.onNodeWithText("선택 해제 (1)")), SAME_ROW)
    }

    @Test
    fun narrowPane_theToolsStayAboveTheTitle() {
        show(movies, NARROW)

        assertTrue(composeTestRule.onNodeWithText("선택").getUnclippedBoundsInRoot().bottom <= title("Movies").getUnclippedBoundsInRoot().top)
    }

    @Test
    fun storageRoot_isNamedOnceByTheTitleAndHasNoBreadcrumbs() {
        show(storage, WIDE)

        composeTestRule.onAllNodesWithText("내장 저장소").assertCountEquals(1)
        title("내장 저장소").assertIsDisplayed()
    }

    @Test
    fun search_keepsItsTextAndFocusWhenThePaneNarrows() {
        show(movies, WIDE)
        composeTestRule.onNodeWithContentDescription("검색").assertIsDisplayed()
        composeTestRule.runOnUiThread { search = FolderSearch("") }
        composeTestRule.onNode(hasSetTextAction()).performTextInput("trip")

        paneWidth = NARROW
        composeTestRule.waitForIdle()

        composeTestRule.onNode(hasSetTextAction() and hasText("trip")).assertIsFocused()
    }
}

private val WIDE = 900.dp
private val NARROW = 360.dp
private const val SAME_ROW = 2f
