package com.doggy.clip_manager.feature.collections

import android.Manifest
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.data.repository.StoredFileRepository
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenSlot
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.model.StoredFile
import com.doggy.clip_manager.core.model.StoredFileQuery
import com.doggy.clip_manager.core.operation.NAME_FIELD_TAG
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.ui.LocalThumbnailLoader
import com.doggy.clip_manager.core.ui.ThumbnailLoader
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

private const val TIMEOUT_MS = 5_000L
private const val HOUR_MS = 3_600_000L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w360dp-h800dp")
class CollectionsRouteTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var fixture: CollectionsFixture
    private lateinit var operations: OperationViewModel
    private val navigator = RecordingNavigator()
    private val savedState = SavedStateHandle()
    private val now = System.currentTimeMillis()

    @Before
    fun setUp() {
        val archives = ArchiveRepository()
        fixture = CollectionsFixture(folder.root)
        operations = OperationViewModel(FileOperationRepository(compose.activity, archives), TrashRepository(compose.activity, archives) { 0L })
    }

    private fun show(granted: Boolean = true, viewModel: CollectionsViewModel = fixture.viewModel(savedState)) {
        if (granted) {
            shadowOf(compose.activity.application)
                .grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
        compose.setContent {
            CompositionLocalProvider(LocalThumbnailLoader provides ThumbnailLoader { _, _ -> null }) {
                CollectionsRoute(navigator = navigator, viewModel = viewModel, operations = operations)
            }
        }
    }

    private fun count(text: String): Int = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().size

    private fun waitFor(vararg texts: String) = compose.waitRunningMain(TIMEOUT_MS) { texts.all { count(it) == 1 } }

    private fun waitGone(vararg texts: String) = compose.waitRunningMain(TIMEOUT_MS) { texts.all { count(it) == 0 } }

    private fun showCollection(label: String) {
        val chip = hasText(label) and isSelectable()
        compose.onNodeWithTag(COLLECTION_CHIPS_TAG).performScrollToNode(chip)
        compose.onNode(chip).performClick()
    }

    private fun select(name: String) = compose.onNodeWithText(name).performTouchInput { longClick() }

    private fun runBarAction(label: String) {
        if (count(label) == 0) compose.onNodeWithContentDescription("더보기").performClick()
        compose.onNodeWithText(label).performClick()
    }

    private fun pressBarButton(label: String) {
        val button = hasClickAction() and (hasText(label) or hasContentDescription(label))
        compose.waitRunningMain(TIMEOUT_MS) { compose.onAllNodes(button).fetchSemanticsNodes().size == 1 }
        compose.onNode(button).performClick()
    }

    private fun topOf(text: String): Float = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top

    @Test
    fun recent_listsEveryTypeNewestFirstUnderItsAge() {
        fixture.file("DCIM/old.jpg", modifiedMillis = HOUR_MS)
        fixture.file("Download/book.cbz", modifiedMillis = now + HOUR_MS)
        fixture.file("Movies/clip.mp4", modifiedMillis = now + 2 * HOUR_MS)

        show()

        waitFor("clip.mp4", "book.cbz", "old.jpg", "오늘", "이전", "DCIM")
        assertEquals(0, count("어제"))
        val order = listOf("오늘", "clip.mp4", "book.cbz", "이전", "old.jpg")
        assertEquals(order, order.sortedBy(::topOf))
        compose.onNode(hasText("이전") and isHeading()).assertExists()
    }

    @Test
    fun chips_showComicsDocumentsAndDownloadsWithoutAges() {
        fixture.file("Comics/book.CBZ")
        fixture.file("Documents/계약서.hwp")
        fixture.file("Documents/paper.pdf")
        fixture.file("Documents/Main.kt")
        fixture.file("Download/deep/setup.apk")
        fixture.file("Downloads of a friend/other.apk")
        show()
        waitFor("book.CBZ", "Main.kt")

        showCollection("만화")
        waitFor("book.CBZ")
        waitGone("paper.pdf", "setup.apk", "오늘")

        showCollection("문서")
        waitFor("계약서.hwp", "paper.pdf")
        waitGone("book.CBZ", "Main.kt", "setup.apk")

        showCollection("다운로드")
        waitFor("setup.apk", "Download/deep")
        waitGone("paper.pdf", "other.apk")
    }

    @Test
    fun chosenChip_isShownAgainAfterTheProcessDied() {
        fixture.file("book.cbz")
        fixture.file("paper.pdf")
        savedState["collections.shown"] = FileCollection.COMICS

        show()

        waitFor("book.cbz")
        assertEquals(0, count("paper.pdf"))
    }

    @Test
    fun hiddenFiles_neitherShowNorTakeThePlaceOfVisibleOnes() {
        repeat(RECENT_LIMIT) { fixture.file(".cache/$it.tmp", modifiedMillis = now + HOUR_MS) }
        fixture.file("WhatsApp/.nomedia", modifiedMillis = now + HOUR_MS)
        fixture.file("DCIM/photo.jpg")

        show()

        waitFor("photo.jpg")
        assertEquals(0, count(".nomedia"))
        assertEquals(0, count("0.tmp"))
    }

    @Test
    fun folderHiddenFromGalleries_showsItsBooksButNotItsMedia() {
        fixture.file("Comics/.nomedia")
        fixture.file("Comics/series/book.cbz")
        fixture.file("Comics/series/page.jpg")
        fixture.file("Comics/series/trailer.mp4")
        fixture.file("DCIM/photo.jpg")

        show()

        waitFor("book.cbz", "photo.jpg")
        assertEquals(0, count("page.jpg"))
        assertEquals(0, count("trailer.mp4"))
    }

    @Test
    fun recent_stopsAtItsLimitAndDownloadsDoNot() {
        repeat(RECENT_LIMIT + 1) { fixture.file("Download/$it.txt", modifiedMillis = now - it * HOUR_MS) }
        show()
        waitFor("0.txt")

        compose.onNodeWithText("선택").performClick()
        pressBarButton("전체 선택")
        assertEquals(RECENT_LIMIT, operations.selected.value.size)
        compose.runOnUiThread { operations.clearSelection() }
        waitFor("선택")

        showCollection("다운로드")
        waitGone("오늘")
        waitFor("0.txt", "선택")
        compose.onNode(hasScrollToIndexAction() and !hasTestTag(COLLECTION_CHIPS_TAG)).performScrollToIndex(RECENT_LIMIT)
        waitFor("$RECENT_LIMIT.txt")
    }

    @Test
    fun emptyCollection_saysWhatIsMissingAndKeepsTheChips() {
        show()

        waitFor("최근 파일이 없습니다")
        compose.onNodeWithText("선택").assertDoesNotExist()
        mapOf("만화" to "CBZ 만화가 없습니다", "문서" to "문서가 없습니다", "다운로드" to "다운로드 폴더가 비어 있습니다").forEach { (chip, text) ->
            showCollection(chip)
            waitFor(text)
        }
    }

    @Test
    fun whileTheFirstQueryRuns_nothingIsCalledEmpty() {
        val answer = CompletableDeferred<Result<List<StoredFile>>>()
        show(viewModel = fixture.viewModel(stored = object : StoredFileRepository {
            override suspend fun find(query: StoredFileQuery) = answer.await()
        }))
        compose.waitForIdle()
        assertEquals(0, count("최근 파일이 없습니다"))

        answer.complete(Result.success(emptyList()))

        waitFor("최근 파일이 없습니다")
    }

    @Test
    fun failedQuery_offersARetryThatBringsTheList() {
        fixture.file("a.mp4")
        fixture.failure = IOException("no index")
        show()
        waitFor("파일 목록을 불러오지 못했습니다")
        assertEquals(0, count("최근 파일이 없습니다"))

        fixture.failure = null
        compose.onNodeWithText("다시 시도").performClick()

        waitFor("a.mp4")
    }

    @Test
    fun withoutStorageAccess_asksForIt() {
        fixture.file("a.mp4")

        show(granted = false)

        waitFor("저장소 접근 권한이 필요합니다", "권한 허용")
        assertEquals(0, count("a.mp4"))
    }

    @Test
    fun file_opensWithTheWholeListAsItsQueue() {
        val book = fixture.file("book.cbz", modifiedMillis = now)
        val clip = fixture.file("clip.mp4", modifiedMillis = now - 2_000)
        fixture.file("setup.apk", modifiedMillis = now - 4_000)
        val paper = fixture.file("paper.pdf", modifiedMillis = now - 6_000)
        show()
        waitFor("clip.mp4")

        compose.onNodeWithText("clip.mp4").performClick()

        val video = OpenRequest.Video(clip.path)
        val queue = listOf(OpenRequest.File(FileOperationSource.Local(book)), video, OpenRequest.File(FileOperationSource.Local(paper)))
        assertEquals(listOf(OpenSlot(video, queue)), navigator.opened)
    }

    @Test
    fun archive_isShownInTheFilesTab() {
        val zip = fixture.file("photos.zip")
        show()
        waitFor("photos.zip")

        compose.onNodeWithText("photos.zip").performClick()

        assertEquals(FileOperationSource.Local(zip), navigator.browsing)
        assertEquals(emptyList<OpenSlot<OpenRequest>>(), navigator.opened)
    }

    @Test
    fun fileThisAppCannotShow_isHandedToAnotherApp() {
        fixture.file("letter.hwp")
        show()
        waitFor("letter.hwp")

        compose.onNodeWithText("letter.hwp").performClick()

        val app = shadowOf(compose.activity.application)
        compose.waitRunningMain(TIMEOUT_MS) { app.peekNextStartedActivity() != null }
        val view = IntentCompat.getParcelableExtra(app.nextStartedActivity, Intent.EXTRA_INTENT, Intent::class.java)
        assertEquals(Intent.ACTION_VIEW, view?.action)
        assertEquals("letter.hwp", view?.data?.lastPathSegment?.substringAfterLast('/'))
    }

    @Test
    fun folderButton_showsTheFolderOfTheFile() {
        val paper = fixture.file("Documents/work/paper.pdf")
        show()
        waitFor("paper.pdf", "Documents/work")

        compose.onNodeWithContentDescription("paper.pdf 폴더 열기").performClick()

        assertEquals(FileOperationSource.Local(checkNotNull(paper.parentFile)), navigator.browsing)
    }

    @Test
    fun fileOnACard_namesTheCard() {
        fixture.volumes.value = listOf(StorageVolume("SD 카드", File(folder.root, "card")))
        fixture.file("card/Comics/book.cbz")
        fixture.file("card/.hidden/secret.cbz")

        show()

        waitFor("book.cbz", "SD 카드/Comics")
        assertEquals(0, count("secret.cbz"))
    }

    @Test
    fun fileOnACardThatWasTakenOut_leavesTheList() {
        val card = File(folder.root, "card")
        fixture.volumes.value = listOf(StorageVolume("SD 카드", card))
        fixture.file("card/book.cbz")
        fixture.file("a.mp4")
        show()
        waitFor("book.cbz", "a.mp4")

        card.deleteRecursively()
        fixture.volumes.value = emptyList()

        waitGone("book.cbz")
        waitFor("a.mp4")
    }

    @Test
    fun changesOfOtherApps_showAfterReturning() {
        val clip = fixture.file("a.mp4")
        fixture.file("b.mp4")
        show()
        waitFor("a.mp4", "b.mp4")

        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        clip.delete()
        fixture.file("c.mp4")
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        waitGone("a.mp4")
        waitFor("b.mp4", "c.mp4")
    }

    @Test
    fun deletedSelection_leavesTheListAndReturnsFromTheTrash() {
        val clip = fixture.file("Movies/a.mp4")
        fixture.file("Movies/b.mp4")
        show()
        waitFor("a.mp4", "b.mp4")
        select("a.mp4")

        runBarAction("삭제")
        waitGone("a.mp4")
        waitFor("b.mp4", "선택")
        assertFalse(clip.exists())

        compose.waitRunningMain(TIMEOUT_MS) { operations.shellUndoableTrash.value.isNotEmpty() && !operations.busy.value }
        compose.runOnUiThread { operations.undoTrash(operations.shellUndoableTrash.value, inShell = true) }
        waitFor("a.mp4", "b.mp4")
        assertTrue(clip.exists())
    }

    @Test
    fun selection_dropsAFileThatIsGone() {
        val kept = fixture.file("a.mp4")
        val gone = fixture.file("b.mp4")
        show()
        waitFor("a.mp4", "b.mp4")
        select("a.mp4")
        compose.onNodeWithText("b.mp4").performClick()
        waitFor("선택 해제 (2)")

        gone.delete()
        compose.runOnUiThread { operations.filesChanged() }
        waitFor("선택 해제 (1)")
        assertEquals(listOf(FileOperationSource.Local(kept)), operations.selected.value)

        kept.delete()
        compose.runOnUiThread { operations.filesChanged() }
        waitFor("최근 파일이 없습니다")
        compose.waitRunningMain(TIMEOUT_MS) { !operations.selectionMode.value }
    }

    @Test
    fun invert_selectsTheRestOfTheList() {
        fixture.file("a.mp4", modifiedMillis = now)
        val others = listOf("b.pdf", "c.cbz").mapIndexed { i, name -> fixture.file(name, modifiedMillis = now - 2_000L * (i + 1)) }
        show()
        waitFor("a.mp4", "b.pdf", "c.cbz")
        select("a.mp4")

        pressBarButton("반전")

        assertEquals(others.map { FileOperationSource.Local(it) }, operations.selected.value)
    }

    @Test
    fun selectionOfAnotherTab_endsWhenTheTabOpens() {
        val clip = fixture.file("a.mp4")
        compose.runOnUiThread { operations.beginSelection(FileOperationSource.Local(clip)) }

        show()

        waitFor("a.mp4", "선택")
        assertFalse(operations.selectionMode.value)
    }

    @Test
    fun back_whileSelecting_endsTheSelection() {
        fixture.file("a.mp4")
        show()
        waitFor("a.mp4")
        select("a.mp4")
        waitFor("선택 해제 (1)")

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

        waitFor("a.mp4", "선택")
        assertFalse(compose.activity.isFinishing)
    }

    @Test
    fun zip_ofSeveralFilesIsNamedAfterTheCollectionAndWrittenWhereTheDialogSays() {
        fixture.file("Movies/a.mp4")
        fixture.file("Movies/b.mp4")
        show()
        waitFor("a.mp4", "b.mp4")
        select("a.mp4")
        compose.onNodeWithText("b.mp4").performClick()

        runBarAction("ZIP")
        waitFor("최근.zip", "${folder.root.path}에 저장됩니다")
        compose.onNodeWithTag(NAME_FIELD_TAG).performTextReplacement("trip")
        compose.onNodeWithText("만들기").performClick()

        compose.waitRunningMain(TIMEOUT_MS) { File(folder.root, "trip.zip").length() > 0 && !operations.busy.value }
        waitGone("ZIP 만들기")
    }
}
