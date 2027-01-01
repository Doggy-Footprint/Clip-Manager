package com.doggy.clip_manager.feature.cleanup

import android.Manifest
import android.content.Intent
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.SavedStateHandle
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenSlot
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.ui.LocalThumbnailLoader
import com.doggy.clip_manager.core.ui.ThumbnailLoader
import java.io.File
import java.io.IOException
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config

private const val TIMEOUT_MS = 5_000L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w360dp-h800dp")
class CleanupRouteTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var fixture: CleanupFixture
    private lateinit var operations: OperationViewModel
    private val navigator = RecordingNavigator()
    private val savedState = SavedStateHandle()

    @Before
    fun setUp() {
        fixture = CleanupFixture(folder.root)
        val archives = ArchiveRepository()
        operations = OperationViewModel(FileOperationRepository(compose.activity, archives), TrashRepository(compose.activity, archives) { 0L })
    }

    private fun show(granted: Boolean = true) {
        if (granted) {
            Shadows.shadowOf(compose.activity.application)
                .grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
        val viewModel = fixture.viewModel(savedState)
        val duplicates = DuplicatesFixture(folder.root).duplicates()
        compose.setContent {
            CompositionLocalProvider(LocalThumbnailLoader provides ThumbnailLoader { _, _ -> null }) {
                CleanupRoute(navigator = navigator, viewModel = viewModel, duplicates = duplicates, operations = operations)
            }
        }
    }

    private fun count(text: String): Int = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().size

    private fun waitFor(vararg texts: String) = compose.waitRunningMain(TIMEOUT_MS) { texts.all { count(it) == 1 } }

    private fun waitGone(vararg texts: String) = compose.waitRunningMain(TIMEOUT_MS) { texts.all { count(it) == 0 } }

    private fun showOnly(label: String) {
        val chip = hasText(label) and isSelectable()
        compose.onNodeWithTag(TYPE_CHIPS_TAG).performScrollToNode(chip)
        compose.onNode(chip).performClick()
    }

    private fun select(name: String) = compose.onNodeWithText(name).performTouchInput { longClick() }

    private fun selectAll() {
        val button = hasClickAction() and (hasText("전체 선택") or hasContentDescription("전체 선택"))
        compose.waitRunningMain(TIMEOUT_MS) { compose.onAllNodes(button).fetchSemanticsNodes().size == 1 }
        compose.onNode(button).performClick()
    }

    private fun nextStartedAction(): String? = Shadows.shadowOf(compose.activity).nextStartedActivity?.action

    private fun delete() = compose.onNodeWithText("삭제").performClick()

    private fun local(vararg files: File) = files.map { FileOperationSource.Local(it) }

    @Test
    fun space_isSplitByTypeOverEveryFile() {
        fixture.file("Movies/trip.mkv", megabytes = 3_000)
        fixture.file("Movies/clip.mp4", megabytes = 50)
        fixture.file("DCIM/a.jpg", megabytes = 7)
        fixture.file("Music/song.mp3", megabytes = 8)
        fixture.file("Comics/one.cbz", megabytes = 40)
        fixture.file("Documents/report.pdf", megabytes = 2)
        fixture.file("Documents/letter.HWP", megabytes = 3)
        fixture.file("Download/backup.zip", megabytes = 20)
        fixture.file("Download/noextension", megabytes = 1)

        show()

        waitFor("저장된 파일 3.1 GB", "동영상 3.0 GB", "이미지 7.0 MB", "음성 8.0 MB", "만화 40 MB", "문서 5.0 MB", "기타 21 MB")
    }

    @Test
    fun filesOver100MB_areListedLargestFirstWithWhereTheyAre() {
        fixture.file("Movies/medium.mkv", megabytes = 200)
        fixture.file("Download/games/huge.zip", megabytes = 4_000)
        fixture.file("DCIM/just-enough.mp4", megabytes = 100)
        fixture.file("DCIM/small.mp4", megabytes = 99)
        fixture.volumes.value = listOf(StorageVolume("SD 카드", File(folder.root, "Movies")))

        show()

        waitFor("medium.mkv", "huge.zip", "just-enough.mp4", "Download/games", "SD 카드")
        compose.onNodeWithText("small.mp4").assertDoesNotExist()
        val tops = listOf("huge.zip", "medium.mkv", "just-enough.mp4").map { compose.onNodeWithText(it).fetchSemanticsNode().positionInRoot.y }
        assertEquals(tops.sorted(), tops)
    }

    @Test
    fun opening_selectsNothingAndEndsTheSelectionOfAnotherTab() {
        val movie = fixture.file("a.mkv", megabytes = 200)
        compose.runOnUiThread { operations.beginSelection(FileOperationSource.Local(movie)) }

        show()

        waitFor("a.mkv", "선택")
        assertFalse(operations.selectionMode.value)
        assertEquals(emptyList<FileOperationSource>(), operations.selected.value)
        compose.onNodeWithText("삭제").assertDoesNotExist()
    }

    @Test
    fun chip_leavesOneTypeAndDropsHiddenFilesFromTheSelection() {
        val movie = fixture.file("a.mkv", megabytes = 200)
        fixture.file("b.zip", megabytes = 300)
        show()
        waitFor("a.mkv", "b.zip")
        select("a.mkv")
        compose.onNodeWithText("b.zip").performClick()
        waitFor("선택한 파일 500 MB")

        showOnly("동영상")

        waitGone("b.zip")
        waitFor("a.mkv", "선택한 파일 200 MB")
        assertEquals(local(movie), operations.selected.value)
        showOnly("만화")
        waitFor("100 MB가 넘는 만화 파일이 없습니다")
        assertFalse(operations.selectionMode.value)
    }

    @Test
    fun selectAll_takesOnlyTheTypeThatIsShown() {
        fixture.file("a.mkv", megabytes = 200)
        val archive = fixture.file("b.zip", megabytes = 300)
        show()
        waitFor("a.mkv", "b.zip")
        showOnly("기타")
        waitGone("a.mkv")

        compose.onNodeWithText("선택").performClick()
        selectAll()

        waitFor("선택한 파일 300 MB")
        assertEquals(local(archive), operations.selected.value)
    }

    @Test
    fun chosenType_isStillChosenAfterTheProcessWasKilled() {
        savedState["cleanup.only"] = StorageType.VIDEO
        fixture.file("a.mkv", megabytes = 200)
        fixture.file("b.zip", megabytes = 300)

        show()

        waitFor("a.mkv")
        compose.onNodeWithText("b.zip").assertDoesNotExist()
    }

    @Test
    fun deletedFiles_leaveTheListAndReturnFromTheTrash() {
        val movie = fixture.file("a.mkv", megabytes = 200)
        fixture.file("b.zip", megabytes = 300)
        show()
        waitFor("a.mkv", "b.zip", "저장된 파일 500 MB")
        select("a.mkv")

        delete()

        waitGone("a.mkv")
        waitFor("b.zip", "저장된 파일 300 MB", "선택")
        assertFalse(movie.exists())
        compose.waitRunningMain(TIMEOUT_MS) { operations.shellUndoableTrash.value.isNotEmpty() && !operations.busy.value }
        compose.runOnUiThread { operations.undoTrash(operations.shellUndoableTrash.value, inShell = true) }
        waitFor("a.mkv", "b.zip", "저장된 파일 500 MB")
        assertTrue(movie.exists())
    }

    @Test
    fun fileThatCannotBeDeleted_staysListedWithAMessage() {
        val movie = fixture.file("a.mkv", megabytes = 200)
        File(Environment.getExternalStorageDirectory(), ".clip_trash").writeText("a file where the trash folder should be")
        show()
        waitFor("a.mkv")
        select("a.mkv")

        delete()

        compose.waitRunningMain(TIMEOUT_MS) { operations.shellMessage.value != null && !operations.busy.value }
        waitFor("a.mkv", "선택")
        assertTrue(movie.exists())
    }

    @Test
    fun moreThan500LargeFiles_showTheLargest500AndSaySoWhileTotalsCountAll() {
        repeat(502) { fixture.file("Movies/$it.mkv", megabytes = 1_000L - it) }

        show()

        waitFor("가장 큰 500개만 보입니다. 모두 502개입니다.", "저장된 파일 376 GB")
        compose.onNodeWithTag(CLEANUP_LIST_TAG).performScrollToNode(hasText("499.mkv"))
        compose.onNodeWithText("500.mkv").assertDoesNotExist()
        compose.onNodeWithText("501.mkv").assertDoesNotExist()
    }

    @Test
    fun noLargeFile_saysSoAndStillSplitsTheSpace() {
        fixture.file("small.mp4", megabytes = 5)

        show()

        waitFor("100 MB가 넘는 파일이 없습니다", "저장된 파일 5.0 MB", "동영상 5.0 MB")
        assertEquals(0, compose.onAllNodes(hasText("0 B", substring = true)).fetchSemanticsNodes().size)
        compose.onNodeWithText("선택").assertDoesNotExist()
    }

    @Test
    fun untilTheFilesAreRead_nothingIsSaidAboutThem() {
        fixture.file("a.mkv", megabytes = 200)
        val answers = CompletableDeferred<Unit>().also { fixture.answers = it }
        show()
        compose.waitForIdle()
        assertEquals(0, count("100 MB가 넘는 파일이 없습니다"))
        assertEquals(0, count("a.mkv"))

        answers.complete(Unit)

        waitFor("a.mkv")
    }

    @Test
    fun failedRead_offersARetryInsteadOfAnEmptyList() {
        fixture.file("a.mkv", megabytes = 200)
        fixture.failure = IOException("no index")
        show()
        waitFor("파일 목록을 읽지 못했습니다", "다시 시도")
        assertEquals(0, count("100 MB가 넘는 파일이 없습니다"))

        fixture.failure = null
        compose.onNodeWithText("다시 시도").performClick()

        waitFor("a.mkv")
    }

    @Test
    fun withoutStorageAccess_asksForIt() {
        fixture.file("a.mkv", megabytes = 200)

        show(granted = false)

        waitFor("저장소 접근 권한이 필요합니다", "권한 허용")
        compose.onNodeWithText("a.mkv").assertDoesNotExist()
    }

    @Test
    fun back_whileSelecting_endsTheSelection() {
        fixture.file("a.mkv", megabytes = 200)
        show()
        waitFor("a.mkv")
        select("a.mkv")
        waitFor("선택 해제 (1)")

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

        waitFor("a.mkv", "선택")
        assertFalse(compose.activity.isFinishing)
    }

    @Test
    fun file_opensInTheViewerWithTheOtherViewableFilesAsItsQueue() {
        val comic = fixture.file("one.cbz", megabytes = 300)
        val movie = fixture.file("a.mkv", megabytes = 200)
        fixture.file("b.zip", megabytes = 150)
        show()
        waitFor("a.mkv")

        compose.onNodeWithText("a.mkv").performClick()

        val queue = listOf(OpenRequest.File(FileOperationSource.Local(comic)), OpenRequest.Video(movie.path))
        assertEquals(listOf(OpenSlot(queue[1], queue)), navigator.opened)
    }

    @Test
    fun archive_opensInTheFilesTabAndAnUnknownFileInAnotherApp() {
        val archive = fixture.file("b.ZIP", megabytes = 150)
        fixture.file("installer.apk", megabytes = 200)
        show()
        waitFor("b.ZIP", "installer.apk")

        compose.onNodeWithText("installer.apk").performClick()
        compose.waitRunningMain(TIMEOUT_MS) { nextStartedAction() == Intent.ACTION_CHOOSER }

        compose.onNodeWithText("b.ZIP").performClick()
        assertEquals(FileOperationSource.Local(archive), navigator.browsing)
        assertEquals(emptyList<OpenSlot<OpenRequest>>(), navigator.opened)
    }
}
