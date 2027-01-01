package com.doggy.clip_manager.feature.cleanup

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.ui.LocalThumbnailLoader
import com.doggy.clip_manager.core.ui.ThumbnailLoader
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import org.junit.After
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
@Config(sdk = [29], qualifiers = "w360dp-h1600dp")
class DuplicatesRouteTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var fixture: DuplicatesFixture
    private lateinit var operations: OperationViewModel
    private lateinit var largeFiles: CleanupViewModel
    private lateinit var duplicates: DuplicatesViewModel
    private val navigator = RecordingNavigator()
    private var tabShown by mutableStateOf(true)

    @Before
    fun setUp() {
        fixture = DuplicatesFixture(folder.root)
        val archives = ArchiveRepository()
        operations = OperationViewModel(FileOperationRepository(compose.activity, archives), TrashRepository(compose.activity, archives) { 0L })
        Shadows.shadowOf(compose.activity.application)
            .grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }

    @After
    fun releaseTheScan() {
        fixture.held?.countDown()
        fixture.release()
    }

    @Composable
    private fun Tab() {
        CompositionLocalProvider(LocalThumbnailLoader provides ThumbnailLoader { _, _ -> null }) {
            if (tabShown) CleanupRoute(navigator = navigator, viewModel = largeFiles, duplicates = duplicates, operations = operations)
        }
    }

    private fun show(savedState: SavedStateHandle = SavedStateHandle()) {
        largeFiles = fixture.largeFiles(savedState)
        duplicates = fixture.duplicates(savedState)
        compose.setContent { Tab() }
    }

    private fun showDuplicates() {
        show()
        waitFor("중복 찾기")
        compose.onNodeWithText("중복 찾기").performClick()
    }

    private fun count(text: String): Int = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().size

    private fun waitFor(vararg texts: String) = compose.waitRunningMain(TIMEOUT_MS) { texts.all { count(it) == 1 } }

    private fun waitGone(vararg texts: String) = compose.waitRunningMain(TIMEOUT_MS) { texts.all { count(it) == 0 } }

    private fun waitUntilDeleted() =
        compose.waitRunningMain(TIMEOUT_MS) { operations.shellUndoableTrash.value.isNotEmpty() && !operations.busy.value }

    private fun box(path: String): SemanticsNodeInteraction {
        val place = path.substringBeforeLast('/', "최상위 폴더")
        return compose.onNodeWithContentDescription("${place}의 ${path.substringAfterLast('/')} 삭제 선택")
    }

    private fun markAllButSuggested() = compose.onNodeWithText("추천 파일만 남기고 선택").performClick()

    private fun delete() = compose.onNodeWithText("삭제").performClick()

    private fun pressBack() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    @Test
    fun copies_areListedInGroupsWithNothingMarkedAndTheOldestOutsideDownloadsSuggested() {
        fixture.file("Download/trip.mp4", seed = 3, day = 1)
        fixture.file("Movies/trip (1).mp4", seed = 3, day = 5)
        fixture.file("DCIM/trip.mp4", seed = 3, day = 4)
        fixture.file("DCIM/other.mp4", seed = 5)

        showDuplicates()

        waitFor("모두 찾았습니다", "1묶음 · 줄일 수 있는 공간 2.2 MB", "3개 · 각 1.1 MB", "보관 추천")
        assertEquals(0, count("other.mp4"))
        assertEquals(0, compose.onAllNodes(hasText("삭제")).fetchSemanticsNodes().size)
        listOf("Download/trip.mp4", "Movies/trip (1).mp4", "DCIM/trip.mp4").forEach { box(it).assertIsOff().assertIsEnabled() }

        markAllButSuggested()

        box("DCIM/trip.mp4").assertIsOff()
        box("Download/trip.mp4").assertIsOn()
        box("Movies/trip (1).mp4").assertIsOn()
        waitFor("2개 선택 · 2.2 MB")
    }

    @Test
    fun copyInAHiddenFolder_isNotSuggestedOverOneTheUserSees() {
        fixture.file(".cache/trip.mp4", seed = 3, day = 1)
        fixture.file("Download/trip.mp4", seed = 3, day = 5)
        showDuplicates()
        waitFor("보관 추천")

        markAllButSuggested()

        box(".cache/trip.mp4").assertIsOn()
        box("Download/trip.mp4").assertIsOff()
    }

    @Test
    fun lastKeptCopy_cannotBeMarkedUntilAnotherIsKept() {
        fixture.file("a.mp4", seed = 3)
        fixture.file("b.mp4", seed = 3)
        showDuplicates()
        waitFor("보관 추천")

        box("a.mp4").performClick()
        box("b.mp4").assertIsNotEnabled().performClick()

        waitFor("이 파일은 남습니다", "1개 선택 · 1.1 MB")
        box("b.mp4").assertIsOff()
        box("a.mp4").performClick()
        box("b.mp4").assertIsEnabled().performClick().assertIsOn()
        box("a.mp4").assertIsNotEnabled()
    }

    @Test
    fun unmark_clearsEveryMarkAndUnlocksTheKeptCopy() {
        fixture.file("a.mp4", seed = 3, day = 1)
        fixture.file("b.mp4", seed = 3, day = 2)
        showDuplicates()
        waitFor("보관 추천")
        assertEquals(0, count("선택 해제"))
        markAllButSuggested()

        compose.onNodeWithText("선택 해제").performClick()

        waitGone("선택 해제", "삭제")
        box("a.mp4").assertIsOff().assertIsEnabled()
        box("b.mp4").assertIsOff().assertIsEnabled()
    }

    @Test
    fun deletedCopies_goToTheTrashAndComeBackUnmarkedWithUndo() {
        val kept = fixture.file("a.mp4", seed = 3, day = 1)
        val copy = fixture.file("b.mp4", seed = 3, day = 2)
        showDuplicates()
        waitFor("보관 추천")
        markAllButSuggested()

        delete()

        waitFor("중복 파일이 없습니다")
        assertTrue(kept.exists())
        assertFalse(copy.exists())
        waitUntilDeleted()
        compose.runOnUiThread { operations.undoTrash(operations.shellUndoableTrash.value, inShell = true) }
        waitFor("보관 추천", "2개 · 각 1.1 MB")
        assertTrue(copy.exists())
        box("b.mp4").assertIsOff()
    }

    private fun assertNothingIsDeletedAfter(change: (File) -> Unit) {
        val kept = fixture.file("a.mp4", seed = 3, day = 1)
        val copy = fixture.file("b.mp4", seed = 3, day = 2)
        val otherKept = fixture.file("c.mp4", seed = 5, day = 1)
        val otherCopy = fixture.file("d.mp4", seed = 5, day = 2)
        showDuplicates()
        waitFor("모두 찾았습니다")
        markAllButSuggested()
        change(kept)

        delete()

        compose.waitRunningMain(TIMEOUT_MS) { !otherCopy.exists() && !operations.busy.value }
        assertTrue("the only other copy is gone", copy.exists())
        assertTrue(otherKept.exists())
        assertEquals("그사이 바뀐 파일이 있어 1묶음은 지우지 않았습니다. 다시 찾아 주세요.", operations.shellMessage.value)
        waitFor("중복 파일이 없습니다")
    }

    @Test
    fun keptCopyThatIsGone_keepsItsGroupFromBeingDeleted() = assertNothingIsDeletedAfter { it.delete() }

    @Test
    fun keptCopyOfAnotherSize_keepsItsGroupFromBeingDeleted() = assertNothingIsDeletedAfter {
        it.appendBytes(byteArrayOf(1))
        it.setLastModified(86_400_000L)
    }

    @Test
    fun keptCopyWithAnotherDate_keepsItsGroupFromBeingDeleted() = assertNothingIsDeletedAfter { it.setLastModified(3 * 86_400_000L) }

    @Test
    fun copyEditedSinceTheScan_isNotDeleted() {
        fixture.file("a.mp4", seed = 3, day = 1)
        val edited = fixture.file("b.mp4", seed = 3, day = 2)
        showDuplicates()
        waitFor("보관 추천")
        markAllButSuggested()
        edited.setLastModified(9 * 86_400_000L)

        delete()

        compose.waitRunningMain(TIMEOUT_MS) { operations.shellMessage.value != null }
        assertTrue(edited.exists())
        assertFalse(operations.busy.value)
    }

    @Test
    fun keptCopyReplacedByALinkToTheOther_keepsTheGroupFromBeingDeleted() {
        val kept = fixture.file("a.mp4", seed = 3, day = 1)
        val copy = fixture.file("b.mp4", seed = 3, day = 1)
        showDuplicates()
        waitFor("보관 추천")
        markAllButSuggested()
        kept.delete()
        Files.createLink(kept.toPath(), copy.toPath())

        delete()

        compose.waitRunningMain(TIMEOUT_MS) { operations.shellMessage.value != null }
        assertTrue(copy.exists())
    }

    @Test
    fun marks_surviveARotationWithTheLastCopyStillLocked() {
        fixture.file("a.mp4", seed = 3, day = 1)
        fixture.file("b.mp4", seed = 3, day = 2)
        showDuplicates()
        waitFor("보관 추천")
        markAllButSuggested()

        compose.activityRule.scenario.recreate()
        compose.activityRule.scenario.onActivity { it.setContent { Tab() } }

        waitFor("1개 선택 · 1.1 MB", "이 파일은 남습니다")
        box("b.mp4").assertIsOn()
        box("a.mp4").assertIsNotEnabled()
    }

    @Test
    fun rotationDuringAScan_doesNotStopIt() {
        fixture.file("a.mp4", seed = 3)
        fixture.file("b.mp4", seed = 3)
        fixture.held = CountDownLatch(1)
        showDuplicates()
        waitFor("중지")

        compose.activityRule.scenario.recreate()
        compose.activityRule.scenario.onActivity { it.setContent { Tab() } }
        fixture.held?.countDown()

        waitFor("모두 찾았습니다", "보관 추천")
    }

    @Test
    fun otherScope_scansAgainAndMarksNothing() {
        fixture.file("a.mp4", seed = 3, day = 1)
        fixture.file("b.mp4", seed = 3, day = 2)
        fixture.file("note.txt", seed = 5, sizeBytes = 10)
        fixture.file("note copy.txt", seed = 5, sizeBytes = 10)
        showDuplicates()
        waitFor("모두 찾았습니다", "보관 추천")
        assertEquals(0, count("note.txt"))
        markAllButSuggested()

        compose.onNodeWithText("모든 크기").performClick()

        waitFor("모두 찾았습니다", "note.txt")
        waitFor("2묶음 · 줄일 수 있는 공간 1.1 MB")
        assertEquals(0, compose.onAllNodes(hasText("삭제")).fetchSemanticsNodes().size)
        compose.onAllNodes(isToggleable()).fetchSemanticsNodes().indices.forEach { compose.onAllNodes(isToggleable())[it].assertIsOff() }
    }

    @Test
    fun leavingTheTab_cancelsTheScanAndKeepsWhatWasFoundUnmarked() {
        fixture.file("a.mp4", seed = 3, sizeBytes = OVER_A_MEGABYTE + 1)
        fixture.file("b.mp4", seed = 3, sizeBytes = OVER_A_MEGABYTE + 1)
        fixture.file("c.mp4", seed = 5)
        fixture.file("d.mp4", seed = 5)
        fixture.holdAfterReads = 4
        showDuplicates()
        waitFor("보관 추천", "중지")
        markAllButSuggested()
        val reads = fixture.reads

        compose.runOnUiThread { tabShown = false }
        compose.waitForIdle()
        fixture.release()

        compose.waitRunningMain(TIMEOUT_MS) { duplicates.state.value.phase == ScanPhase.Stopped }
        assertTrue(fixture.reads <= reads + 1)
        compose.runOnUiThread { tabShown = true }
        waitFor("찾기를 멈췄습니다", "다시 찾기", "보관 추천", "1묶음 · 줄일 수 있는 공간 1.1 MB")
        assertEquals(0, compose.onAllNodes(hasText("삭제")).fetchSemanticsNodes().size)
    }

    @Test
    fun watchingACopyInFullscreen_keepsTheMarks() {
        fixture.file("a.mp4", seed = 3)
        fixture.file("b.mp4", seed = 3)
        showDuplicates()
        waitFor("보관 추천")
        markAllButSuggested()

        compose.runOnUiThread {
            navigator.setFullscreen(true)
            tabShown = false
        }
        compose.waitForIdle()
        compose.runOnUiThread {
            navigator.setFullscreen(false)
            tabShown = true
        }

        waitFor("1개 선택 · 1.1 MB")
    }

    @Test
    fun stoppedScan_canStartAgain() {
        fixture.file("a.mp4", seed = 3)
        fixture.file("b.mp4", seed = 3)
        fixture.held = CountDownLatch(1)
        showDuplicates()
        waitFor("중지")

        compose.onNodeWithText("중지").performClick()
        fixture.held?.countDown()
        waitFor("찾기를 멈췄습니다")
        compose.onNodeWithText("다시 찾기").performClick()

        waitFor("모두 찾았습니다", "보관 추천")
    }

    @Test
    fun back_unmarksFirstAndThenReturnsToTheLargeFilesWithWhatWasFound() {
        fixture.file("a.mp4", seed = 3)
        fixture.file("b.mp4", seed = 3)
        showDuplicates()
        waitFor("보관 추천")
        markAllButSuggested()
        waitFor("1개 선택 · 1.1 MB")

        pressBack()
        waitGone("1개 선택 · 1.1 MB")
        waitFor("보관 추천")
        pressBack()

        waitFor("큰 파일", "1묶음 · 줄일 수 있는 공간 1.1 MB")
        assertFalse(compose.activity.isFinishing)
    }

    @Test
    fun pageOpenWhenTheProcessWasKilled_waitsForTheUserToScan() {
        fixture.file("a.mp4", seed = 3)
        fixture.file("b.mp4", seed = 3)
        show(SavedStateHandle(mapOf("cleanup.duplicatesOpen" to true)))
        waitFor("중복 찾기", "내용이 똑같은 파일을 찾습니다. 지울 파일은 직접 고르고, 묶음마다 한 개는 항상 남습니다.")
        assertEquals(0, fixture.reads)

        compose.onNodeWithText("중복 찾기").performClick()

        waitFor("보관 추천")
    }

    @Test
    fun noDuplicates_saysSo() {
        fixture.file("a.mp4", seed = 3)
        fixture.file("b.mp4", seed = 5)

        showDuplicates()

        waitFor("중복 파일이 없습니다")
        assertEquals(0, count("추천 파일만 남기고 선택"))
    }

    @Test
    fun failedListing_isNotCalledFreeOfDuplicates() {
        fixture.file("a.mp4", seed = 3)
        fixture.file("b.mp4", seed = 3)
        show()
        waitFor("중복 찾기")
        fixture.failure = IOException("no index")
        compose.onNodeWithText("중복 찾기").performClick()
        waitFor("파일 목록을 읽지 못했습니다")
        assertEquals(0, count("중복 파일이 없습니다"))

        fixture.failure = null
        compose.onNodeWithText("다시 찾기").performClick()

        waitFor("보관 추천")
    }

    @Test
    fun unreadableFiles_areCounted() {
        fixture.file("a.mp4", seed = 3)
        fixture.file("b.mp4", seed = 3)
        assertTrue(fixture.file("c.mp4", seed = 3).setReadable(false))

        showDuplicates()

        waitFor("읽지 못한 파일 1개는 건너뛰었습니다", "2개 · 각 1.1 MB")
    }

    @Test
    fun copy_opensInTheViewerWithoutBeingMarked() {
        val movie = fixture.file("Movies/a.mp4", seed = 3)
        fixture.file("b.mp4", seed = 3)
        showDuplicates()
        waitFor("보관 추천")

        compose.onNodeWithText("a.mp4").performClick()

        assertEquals(OpenRequest.Video(movie.path), navigator.opened.single().request)
        box("Movies/a.mp4").assertIsOff()
    }
}
