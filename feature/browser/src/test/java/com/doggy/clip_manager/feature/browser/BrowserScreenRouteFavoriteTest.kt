package com.doggy.clip_manager.feature.browser

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.repository.TestMetadataStore
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
class BrowserScreenRouteFavoriteTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val metadata = TestMetadataStore()
    private val infos = TestFileInfoRepository(metadata)
    private val identities = TestMediaIdentityRepository(store = metadata)
    private lateinit var root: File

    @Before
    fun createFolders() {
        root = tempFolder.newFolder("bookmark-root")
        File(root, "music").mkdir()
        File(root, "photos/2025").mkdirs()
    }

    private fun favoriteFolders(): Set<String> = runBlocking { infos.observeFavoriteFolders().first() }

    private fun setFavoriteFolders(vararg folders: File) = runBlocking { folders.forEach { infos.setFavoriteFolder(it.path, favorite = true) } }

    private fun showRoute(
        volumes: MutableStateFlow<List<StorageVolume>> = MutableStateFlow(emptyList()),
        layout: EntryLayout = EntryLayout.LIST,
        compact: Boolean = false,
    ) {
        Shadows.shadowOf(composeTestRule.activity.application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val context = composeTestRule.activity
        val archives = ArchiveRepository()
        val browserViewModel = BrowserViewModel(TestDirFileRepository(root, volumes), archives, InMemoryListingOptionsStore(layout = layout), infos, identities, onlyLocalFiles)
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            BrowserScreenRoute(compact = compact, navigator = RecordingNavigator(), viewModel = browserViewModel, operations = operations)
        }
        composeTestRule.waitRunningMain(5_000) { count("photos") > 0 }
    }

    private fun count(text: String): Int = composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().size

    private fun clickable(text: String): SemanticsMatcher = hasText(text) and hasClickAction()

    private fun missing(name: String): String = "$name 폴더가 없습니다. 눌러서 즐겨찾기에서 빼기"

    private fun showsMissing(name: String): Boolean =
        composeTestRule.onAllNodesWithContentDescription(missing(name)).fetchSemanticsNodes().isNotEmpty()

    private fun runMenu(name: String, item: String) {
        composeTestRule.onNodeWithContentDescription("$name 메뉴").performClick()
        composeTestRule.onNodeWithText(item).performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun folder_aFolderPinnedFromItsRowMenuIsOneTapAway() {
        showRoute()

        runMenu("photos", "즐겨찾기에 추가")

        composeTestRule.waitRunningMain(5_000) { count("photos") == 2 }
        composeTestRule.waitRunningMain(5_000) { favoriteFolders() == setOf(File(root, "photos").path) }

        composeTestRule.onNode(clickable("music")).performClick()
        composeTestRule.waitRunningMain(5_000) { count("photos") == 1 }
        composeTestRule.onNode(clickable("photos")).performClick()

        composeTestRule.waitRunningMain(5_000) { count("2025") == 1 }
        composeTestRule.onNode(hasText("photos") and isSelected()).assertExists()
    }

    @Test
    fun folder_unpinningFromTheRowMenuRemovesTheChip() {
        setFavoriteFolders(File(root, "photos"))
        showRoute()
        composeTestRule.waitRunningMain(5_000) { count("photos") == 2 }

        runMenu("photos", "즐겨찾기에서 빼기")

        composeTestRule.waitRunningMain(5_000) { count("photos") == 1 }
        assertEquals(emptySet<String>(), favoriteFolders())
    }

    @Test
    fun folder_theCurrentFolderIsPinnedFromTheFolderActions() {
        showRoute()
        composeTestRule.onNode(clickable("music")).performClick()
        composeTestRule.waitRunningMain(5_000) { count("photos") == 0 }

        composeTestRule.onNodeWithContentDescription("더보기").performClick()
        composeTestRule.onNodeWithText("즐겨찾기에 추가").performClick()

        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodes(hasText("music") and isSelected()).fetchSemanticsNodes().size == 1 }
        assertEquals(setOf(File(root, "music").path), favoriteFolders())

        composeTestRule.onNodeWithContentDescription("더보기").performClick()
        composeTestRule.onNodeWithText("즐겨찾기에서 빼기").performClick()

        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodes(hasText("music") and isSelected()).fetchSemanticsNodes().isEmpty() }
        assertEquals(emptySet<String>(), favoriteFolders())
    }

    @Test
    fun folder_aDeletedFolderShowsAsMissingAndTappingItForgetsIt() {
        setFavoriteFolders(File(root, "music"), File(root, "gone"))
        showRoute()
        composeTestRule.waitRunningMain(5_000) { showsMissing("gone") && !showsMissing("music") }

        runMenu("music", "삭제")

        composeTestRule.waitRunningMain(5_000) { showsMissing("music") }

        composeTestRule.onNodeWithContentDescription(missing("gone")).performClick()

        composeTestRule.waitRunningMain(5_000) { !showsMissing("gone") }
        assertEquals(setOf(File(root, "music").path), favoriteFolders())
        composeTestRule.onNodeWithText("photos").assertExists()
    }

    @Test
    fun folder_aFolderOnAnUnpluggedVolumeShowsAsMissing() {
        val stick = StorageVolume("USB 드라이브", tempFolder.newFolder("5E6F-7A8B"))
        val movies = File(stick.root, "Movies").apply { mkdir() }
        val volumes = MutableStateFlow(listOf(stick))
        setFavoriteFolders(movies)
        showRoute(volumes)
        composeTestRule.waitRunningMain(5_000) { count("Movies") == 1 && !showsMissing("Movies") }

        stick.root.deleteRecursively()
        volumes.value = emptyList()

        composeTestRule.waitRunningMain(5_000) { showsMissing("Movies") }
    }

    @Test
    fun folder_tappingAFolderThatVanishedStaysPutAndSaysSo() {
        val music = File(root, "music")
        setFavoriteFolders(music)
        showRoute()
        composeTestRule.waitRunningMain(5_000) { count("music") == 2 }

        music.delete()
        composeTestRule.onNode(hasText("music") and isSelectable()).performClick()

        composeTestRule.waitRunningMain(5_000) { count("music 폴더가 없습니다") == 1 }
        composeTestRule.waitRunningMain(5_000) { showsMissing("music") }
        composeTestRule.onNodeWithText("photos").assertExists()
        assertEquals(setOf(music.path), favoriteFolders())
    }

    private fun starred(): Int = composeTestRule.onAllNodesWithContentDescription("즐겨찾기", useUnmergedTree = true).fetchSemanticsNodes().size

    private fun putFile(name: String, fingerprint: String?) {
        val file = File(root, name).apply { writeText(name) }
        identities.setFingerprint(file.path, fingerprint)
    }

    private fun favoriteFiles(): Set<String> = runBlocking { infos.observeByPath().first().filterValues { it.favorite }.keys }

    @Test
    fun file_starredFromItsMenuShowsTheStarAndCanBeUnstarred() {
        putFile("song.mp3", "song")
        showRoute()
        assertEquals(0, starred())

        runMenu("song.mp3", "즐겨찾기에 추가")
        composeTestRule.waitRunningMain(5_000) { starred() == 1 }
        assertEquals(setOf(File(root, "song.mp3").path), favoriteFiles())

        runMenu("song.mp3", "즐겨찾기에서 빼기")
        composeTestRule.waitRunningMain(5_000) { starred() == 0 }
        assertEquals(emptySet<String>(), favoriteFiles())
    }

    @Test
    fun file_starredElsewhereShowsTheStarOnEveryCopyInTheGridToo() {
        putFile("a.mp4", "same")
        putFile("b.mp4", "same")
        putFile("c.mp4", "other")
        showRoute(layout = EntryLayout.GRID)

        runBlocking { infos.setFavorite(listOf("same"), MediaKind.VIDEO, favorite = true) }

        composeTestRule.waitRunningMain(5_000) { starred() == 2 }
    }

    @Test
    fun entries_inTheNarrowStripShowTheirStars() {
        putFile("a.mp4", "a")
        runBlocking { infos.setFavorite(listOf("a"), MediaKind.VIDEO, favorite = true) }
        setFavoriteFolders(File(root, "photos"))

        showRoute(compact = true)

        composeTestRule.waitRunningMain(5_000) { starred() == 2 }
    }

    @Test
    fun file_thatIsNoMediaHasNoFavoriteItem() {
        putFile("notes.txt", "notes")
        showRoute()

        composeTestRule.onNodeWithContentDescription("notes.txt 메뉴").performClick()

        composeTestRule.onNodeWithText("정보").assertExists()
        composeTestRule.onNodeWithText("즐겨찾기에 추가").assertDoesNotExist()
    }

    @Test
    fun file_thatCannotBeReadStaysAsItWasAndSaysSo() {
        putFile("broken.mp4", fingerprint = null)
        showRoute()

        runMenu("broken.mp4", "즐겨찾기에 추가")

        composeTestRule.waitRunningMain(5_000) { count("broken.mp4 파일을 읽지 못해 즐겨찾기를 바꾸지 못했습니다") == 1 }
        assertEquals(0, starred())
    }

    @Test
    fun listing_givesItsFilesBackTheInformationTheyHadElsewhere() {
        putFile("moved.mp4", "moved")

        showRoute()

        composeTestRule.waitRunningMain(5_000) { infos.reconciled.any { files -> files.map { it.path } == listOf(File(root, "moved.mp4").path) } }
    }
}
