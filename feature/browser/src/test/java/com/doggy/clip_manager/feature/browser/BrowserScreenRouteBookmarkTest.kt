package com.doggy.clip_manager.feature.browser

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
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
class BrowserScreenRouteBookmarkTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val bookmarkStore = InMemoryBookmarkStore()
    private lateinit var root: File

    @Before
    fun createFolders() {
        root = tempFolder.newFolder("bookmark-root")
        File(root, "music").mkdir()
        File(root, "photos/2025").mkdirs()
    }

    private fun showRoute(volumes: MutableStateFlow<List<StorageVolume>> = MutableStateFlow(emptyList())) {
        Shadows.shadowOf(composeTestRule.activity.application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val context = composeTestRule.activity
        val archives = ArchiveRepository()
        val browserViewModel = BrowserViewModel(TestDirFileRepository(root, volumes), archives, InMemoryListingOptionsStore(), bookmarkStore, onlyLocalFiles)
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            BrowserScreenRoute(navigator = RecordingNavigator(), viewModel = browserViewModel, operations = operations)
        }
        composeTestRule.waitRunningMain(5_000) { count("photos") > 0 }
    }

    private fun count(text: String): Int = composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().size

    private fun clickable(text: String): SemanticsMatcher = hasText(text) and hasClickAction()

    private fun missing(name: String): String = "$name 폴더가 없습니다. 눌러서 즐겨찾기에서 삭제"

    private fun showsMissing(name: String): Boolean =
        composeTestRule.onAllNodesWithContentDescription(missing(name)).fetchSemanticsNodes().isNotEmpty()

    private fun runMenu(name: String, item: String) {
        composeTestRule.onNodeWithContentDescription("$name 메뉴").performClick()
        composeTestRule.onNodeWithText(item).performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun bookmark_aFolderPinnedFromItsRowMenuIsOneTapAway() {
        showRoute()

        runMenu("photos", "즐겨찾기에 추가")

        composeTestRule.waitRunningMain(5_000) { count("photos") == 2 }
        assertEquals(listOf(File(root, "photos")), bookmarkStore.stored)

        composeTestRule.onNode(clickable("music")).performClick()
        composeTestRule.waitRunningMain(5_000) { count("photos") == 1 }
        composeTestRule.onNode(clickable("photos")).performClick()

        composeTestRule.waitRunningMain(5_000) { count("2025") == 1 }
        composeTestRule.onNode(hasText("photos") and isSelected()).assertExists()
    }

    @Test
    fun bookmark_unpinningFromTheRowMenuRemovesTheChip() {
        bookmarkStore.stored = listOf(File(root, "photos"))
        showRoute()
        composeTestRule.waitRunningMain(5_000) { count("photos") == 2 }

        runMenu("photos", "즐겨찾기에서 삭제")

        composeTestRule.waitRunningMain(5_000) { count("photos") == 1 }
        assertEquals(emptyList<File>(), bookmarkStore.stored)
    }

    @Test
    fun bookmark_theCurrentFolderIsPinnedFromTheFolderActions() {
        showRoute()
        composeTestRule.onNode(clickable("music")).performClick()
        composeTestRule.waitRunningMain(5_000) { count("photos") == 0 }

        composeTestRule.onNodeWithContentDescription("더보기").performClick()
        composeTestRule.onNodeWithText("즐겨찾기에 추가").performClick()

        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodes(hasText("music") and isSelected()).fetchSemanticsNodes().size == 1 }
        assertEquals(listOf(File(root, "music")), bookmarkStore.stored)

        composeTestRule.onNodeWithContentDescription("더보기").performClick()
        composeTestRule.onNodeWithText("즐겨찾기에서 삭제").performClick()

        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodes(hasText("music") and isSelected()).fetchSemanticsNodes().isEmpty() }
        assertEquals(emptyList<File>(), bookmarkStore.stored)
    }

    @Test
    fun bookmark_aDeletedFolderShowsAsMissingAndTappingItForgetsIt() {
        bookmarkStore.stored = listOf(File(root, "music"), File(root, "gone"))
        showRoute()
        composeTestRule.waitRunningMain(5_000) { showsMissing("gone") && !showsMissing("music") }

        runMenu("music", "삭제")

        composeTestRule.waitRunningMain(5_000) { showsMissing("music") }

        composeTestRule.onNodeWithContentDescription(missing("gone")).performClick()

        composeTestRule.waitRunningMain(5_000) { !showsMissing("gone") }
        assertEquals(listOf(File(root, "music")), bookmarkStore.stored)
        composeTestRule.onNodeWithText("photos").assertExists()
    }

    @Test
    fun bookmark_aFolderOnAnUnpluggedVolumeShowsAsMissing() {
        val stick = StorageVolume("USB 드라이브", tempFolder.newFolder("5E6F-7A8B"))
        val movies = File(stick.root, "Movies").apply { mkdir() }
        val volumes = MutableStateFlow(listOf(stick))
        bookmarkStore.stored = listOf(movies)
        showRoute(volumes)
        composeTestRule.waitRunningMain(5_000) { count("Movies") == 1 && !showsMissing("Movies") }

        stick.root.deleteRecursively()
        volumes.value = emptyList()

        composeTestRule.waitRunningMain(5_000) { showsMissing("Movies") }
    }

    @Test
    fun bookmark_tappingAFolderThatVanishedStaysPutAndSaysSo() {
        val music = File(root, "music")
        bookmarkStore.stored = listOf(music)
        showRoute()
        composeTestRule.waitRunningMain(5_000) { count("music") == 2 }

        music.delete()
        composeTestRule.onNode(hasText("music") and isSelectable()).performClick()

        composeTestRule.waitRunningMain(5_000) { count("music 폴더가 없습니다") == 1 }
        composeTestRule.waitRunningMain(5_000) { showsMissing("music") }
        composeTestRule.onNodeWithText("photos").assertExists()
        assertEquals(listOf(music), bookmarkStore.stored)
    }
}
