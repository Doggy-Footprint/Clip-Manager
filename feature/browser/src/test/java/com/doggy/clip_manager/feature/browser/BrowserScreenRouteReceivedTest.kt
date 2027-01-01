package com.doggy.clip_manager.feature.browser

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasSetTextAction
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class BrowserScreenRouteReceivedTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val navigator = RecordingNavigator()
    private var browserShown by mutableStateOf(true)
    private lateinit var home: File
    private lateinit var movies: File
    private lateinit var sender: File

    @Before
    fun createFolders() {
        Robolectric.buildContentProvider(SentFilesProvider::class.java).create(SentFilesProvider.AUTHORITY)
        home = tempFolder.newFolder("0")
        movies = File(home, "Movies").apply { mkdir() }
        File(movies, "clip.mp4").writeText("clip")
        sender = tempFolder.newFolder("sender-private")
    }

    @After
    fun forgetSentFiles() = SentFilesProvider.forgetAll()

    private fun showRouteInMovies() {
        Shadows.shadowOf(composeTestRule.activity.application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val context = composeTestRule.activity
        val archives = ArchiveRepository()
        val files = LocalFiles(SourceReader(context, archives)::localFile)
        val browserViewModel = BrowserViewModel(TestDirFileRepository(home), archives, InMemoryListingOptionsStore(), TestFileInfoRepository(), TestMediaIdentityRepository(), files)
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            if (navigator.openState.overlay != null) BackHandler { navigator.closeOverlay() }
            if (browserShown) BrowserScreenRoute(navigator = navigator, viewModel = browserViewModel, operations = operations)
        }
        tap("Movies")
        composeTestRule.waitRunningMain(5_000) { shows("clip.mp4") }
    }

    private fun shows(text: String): Boolean = composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun tap(text: String) {
        composeTestRule.waitRunningMain(5_000) { shows(text) }
        composeTestRule.onNodeWithText(text).performClick()
        composeTestRule.waitForIdle()
    }

    private fun pressBack() {
        composeTestRule.runOnUiThread { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()
    }

    private fun zipOf(dir: File, name: String, vararg paths: String): File {
        val target = File(dir, name)
        ZipOutputStream(target.outputStream()).use { out ->
            paths.forEach { path ->
                out.putNextEntry(ZipEntry(path))
                out.write(path.toByteArray())
                out.closeEntry()
            }
        }
        return target
    }

    private fun send(id: String, zip: File): FileOperationSource.Content =
        FileOperationSource.Content(SentFilesProvider.send(id, zip).toString(), zip.name)

    private fun receive(source: FileOperationSource, firstEntry: String) {
        composeTestRule.runOnUiThread { navigator.browse(source) }
        composeTestRule.waitRunningMain(10_000) { shows(firstEntry) }
    }

    @Test
    fun aPendingBrowse_showsTheSentZipUnderItsOwnNameAndIsConsumed() {
        showRouteInMovies()

        receive(send("photos", zipOf(sender, "photos.zip", "a.png", "notes/b.txt")), "a.png")

        assertNull(navigator.browsing)
        composeTestRule.waitRunningMain(5_000) { shows("photos.zip") && shows("notes") }
        assertFalse(shows("Movies"))
        assertFalse(shows("내장 저장소"))
    }

    @Test
    fun back_fromTheSentZip_returnsToTheFolderAndShowingTheTabAgainDoesNotReopenIt() {
        showRouteInMovies()
        receive(send("photos", zipOf(sender, "photos.zip", "a.png")), "a.png")

        pressBack()
        composeTestRule.waitRunningMain(5_000) { shows("clip.mp4") }
        browserShown = false
        composeTestRule.waitForIdle()
        browserShown = true
        composeTestRule.waitForIdle()

        composeTestRule.waitRunningMain(5_000) { shows("clip.mp4") }
        assertFalse(shows("a.png"))
    }

    private fun selectWithEveryBarAction(name: String) {
        composeTestRule.onNodeWithText(name).performTouchInput { longClick() }
        composeTestRule.waitRunningMain(5_000) { shows("선택 해제 (1)") }
        if (composeTestRule.onAllNodesWithContentDescription("더보기").fetchSemanticsNodes().isNotEmpty()) {
            composeTestRule.onNodeWithContentDescription("더보기").performClick()
            composeTestRule.waitForIdle()
        }
    }

    private fun assertBarOffersNoMoveOrDelete() {
        assertFalse(shows("이동"))
        assertFalse(shows("삭제"))
        assertTrue(shows("복사"))
        assertTrue(shows("ZIP"))
        assertTrue(shows("정보"))
    }

    @Test
    fun aSentZip_offersNoMoveDeleteRenameOrPaste() {
        val zip = zipOf(sender, "photos.zip", "a.png", "b.png")
        showRouteInMovies()
        receive(send("photos", zip), "a.png")

        composeTestRule.onNodeWithContentDescription("a.png 메뉴").performClick()
        composeTestRule.waitForIdle()
        assertFalse(shows("이동"))
        assertFalse(shows("삭제"))
        assertFalse(shows("이름 바꾸기"))
        tap("복사")
        assertFalse(shows("여기에 복사"))

        selectWithEveryBarAction("b.png")

        assertBarOffersNoMoveOrDelete()
        assertEquals(setOf("a.png", "b.png"), ZipFile(zip).use { file -> file.entries().toList().map { it.name }.toSet() })
        assertFalse(shows("여기에 복사"))
    }

    @Test
    fun anEncryptedZipInAFolder_offersNoMoveOrDeleteInTheSelectionBar() {
        File(movies, "secret.zip").outputStream().use { out ->
            checkNotNull(javaClass.getResourceAsStream("/archives/secret.zip")).use { it.copyTo(out) }
        }
        showRouteInMovies()
        tap("secret.zip")
        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNode(hasSetTextAction()).performTextInput("route-secret")
        tap("확인")
        composeTestRule.waitRunningMain(10_000) { shows("inside.txt") }

        selectWithEveryBarAction("inside.txt")

        assertBarOffersNoMoveOrDelete()
    }

    @Test
    fun aZipInAFolder_stillOffersMoveAndDeleteInTheSelectionBar() {
        zipOf(movies, "notes.zip", "todo.txt", "done.txt")
        showRouteInMovies()
        tap("notes.zip")
        composeTestRule.waitRunningMain(5_000) { shows("todo.txt") }

        selectWithEveryBarAction("todo.txt")

        assertTrue(shows("이동"))
        assertTrue(shows("삭제"))
        assertTrue(shows("복사"))
    }

    @Test
    fun aSentZip_canBeCopiedOutIntoTheFolderTheUserCameFrom() {
        showRouteInMovies()
        receive(send("notes", zipOf(sender, "notes.zip", "todo.txt", "done.txt")), "todo.txt")

        composeTestRule.onNodeWithContentDescription("todo.txt 메뉴").performClick()
        tap("복사")
        pressBack()
        tap("여기에 복사")

        composeTestRule.waitRunningMain(5_000) { File(movies, "todo.txt").isFile && shows("todo.txt") }
        assertEquals("todo.txt", File(movies, "todo.txt").readText())
    }

    @Test
    fun aPicturesOnlySentZip_opensInTheComicViewerFromTheSameSource() {
        showRouteInMovies()
        val book = send("book", zipOf(sender, "book.zip", "001.png", "002.png"))
        receive(book, "001.png")

        tap("만화로 보기")

        assertEquals(OpenRequest.File(book, ViewerKind.CBZ), navigator.opened.last().request)
    }

    @Test
    fun aPicturesOnlyZipInAFolder_opensInTheComicViewerToo() {
        val book = zipOf(movies, "book.zip", "001.png", "pages/002.png")
        showRouteInMovies()
        tap("book.zip")
        composeTestRule.waitRunningMain(5_000) { shows("001.png") }

        tap("만화로 보기")

        assertEquals(OpenRequest.File(FileOperationSource.Local(book), ViewerKind.CBZ), navigator.opened.last().request)
    }

    @Test
    fun aSentZipWithOtherFiles_hasNoComicButton() {
        showRouteInMovies()

        receive(send("mixed", zipOf(sender, "mixed.zip", "001.png", "notes.txt")), "001.png")

        composeTestRule.waitRunningMain(5_000) { shows("notes.txt") }
        assertFalse(shows("만화로 보기"))
    }

    @Test
    fun aLocalFolder_opensAndIsConsumed() {
        val trip = File(home, "DCIM/Trip.zip").apply { mkdirs() }
        File(trip, "beach.txt").writeText("beach")
        showRouteInMovies()

        receive(FileOperationSource.Local(trip), "beach.txt")

        assertNull(navigator.browsing)
        pressBack()
        composeTestRule.waitRunningMain(5_000) { shows("Trip.zip") && !shows("beach.txt") }
    }

    @Test
    fun aLocalFolder_leavesTheArchiveThatWasOpen() {
        zipOf(movies, "notes.zip", "todo.txt")
        File(home, "Music").mkdir()
        File(home, "Music/song.mp3").writeText("song")
        showRouteInMovies()
        tap("notes.zip")
        composeTestRule.waitRunningMain(5_000) { shows("todo.txt") }

        receive(FileOperationSource.Local(File(home, "Music")), "song.mp3")

        assertFalse(shows("todo.txt"))
    }

    @Test
    fun aLocalFolderThatIsGone_saysSoAndLeavesYouWhereYouAre() {
        showRouteInMovies()

        receive(FileOperationSource.Local(File(home, "Old trip")), "Old trip 폴더가 없습니다")

        assertNull(navigator.browsing)
        assertTrue(shows("clip.mp4"))
    }
}
