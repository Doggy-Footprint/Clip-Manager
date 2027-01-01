package com.doggy.clip_manager.feature.favorites

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import com.doggy.clip_manager.core.data.operation.ArchiveListing
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenSlot
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.FileStamp
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.operation.NAME_FIELD_TAG
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.ui.LocalThumbnailLoader
import com.doggy.clip_manager.core.ui.ThumbnailLoader
import kotlinx.coroutines.runBlocking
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
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.test.StandardTestDispatcher

private const val TIMEOUT_MS = 5_000L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w360dp-h800dp")
@OptIn(ExperimentalTestApi::class)
class FavoritesRouteTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>(effectContext = StandardTestDispatcher())

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var fixture: FavoritesFixture
    private lateinit var operations: OperationViewModel
    private val navigator = RecordingNavigator()
    private val savedState = SavedStateHandle()
    private val read = CopyOnWriteArrayList<String>()
    private val archives = object : ArchiveRepository() {
        override suspend fun list(archive: File, path: String, password: CharArray?): ArchiveListing {
            read += archive.name
            return super.list(archive, path, password)
        }
    }

    @Before
    fun setUp() {
        fixture = FavoritesFixture(folder.root, archives)
        operations = OperationViewModel(FileOperationRepository(compose.activity, archives), TrashRepository(compose.activity, archives) { 0L })
    }

    private fun show(granted: Boolean = true) {
        if (granted) {
            Shadows.shadowOf(compose.activity.application)
                .grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
        val viewModel = fixture.viewModel(savedState)
        compose.setContent {
            CompositionLocalProvider(LocalThumbnailLoader provides ThumbnailLoader { _, _ -> null }) {
                FavoritesRoute(navigator = navigator, viewModel = viewModel, operations = operations)
            }
        }
    }

    private fun count(text: String): Int = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().size

    private fun waitFor(vararg texts: String) = compose.waitRunningMain(TIMEOUT_MS) { texts.all { count(it) == 1 } }

    private fun waitGone(vararg texts: String) = compose.waitRunningMain(TIMEOUT_MS) { texts.all { count(it) == 0 } }

    private fun heart(name: String) = "$name 즐겨찾기에서 빼기"

    private fun unfavorite(name: String) = compose.onNodeWithContentDescription(heart(name)).performClick()

    private fun showOnly(label: String) {
        val chip = hasText(label) and isSelectable()
        compose.onNodeWithTag(SECTION_CHIPS_TAG).performScrollToNode(chip)
        compose.onNode(chip).performClick()
    }

    private fun select(name: String) = compose.onNodeWithText(name).performTouchInput { longClick() }

    private fun selectAll() {
        val button = hasClickAction() and (hasText("전체 선택") or hasContentDescription("전체 선택"))
        compose.waitRunningMain(TIMEOUT_MS) { compose.onAllNodes(button).fetchSemanticsNodes().size == 1 }
        compose.onNode(button).performClick()
    }

    private fun runBarAction(label: String) {
        if (count(label) == 0) compose.onNodeWithContentDescription("더보기").performClick()
        compose.onNodeWithText(label).performClick()
    }

    private fun assertHasSection(title: String) {
        compose.onNode(hasScrollToNodeAction() and !hasTestTag(SECTION_CHIPS_TAG)).performScrollToNode(hasText(title) and isHeading())
    }

    @Test
    fun favoritesOfEveryKind_areShownTogetherInCountedSections() {
        fixture.favorite("Movies/b.mp4", MediaKind.VIDEO)
        fixture.favorite("Movies/a.mp4", MediaKind.VIDEO)
        fixture.favorite("Pictures/photo.jpg", MediaKind.IMAGE)
        fixture.favorite("Music/song.mp3", MediaKind.AUDIO)
        fixture.favoriteFolder("Download/2024")
        fixture.file("Movies/plain.mp4")

        show()

        waitFor("a.mp4", "b.mp4")
        compose.onNodeWithText("plain.mp4").assertDoesNotExist()
        listOf("동영상 2개", "이미지 1개", "음성 1개", "폴더 1개").forEach(::assertHasSection)
    }

    @Test
    fun chip_leavesOneKindAndTheFirstChipBringsAllBack() {
        fixture.favorite("a.mp4", MediaKind.VIDEO)
        fixture.favorite("song.mp3", MediaKind.AUDIO)
        show()
        waitFor("a.mp4", "song.mp3")

        showOnly("음성")
        waitGone("a.mp4")
        waitFor("song.mp3", "음성 1개")

        showOnly("전체")
        waitFor("a.mp4", "song.mp3")
    }

    @Test
    fun chipOfAKindWithoutFavorites_saysSoAndKeepsTheChips() {
        fixture.favorite("a.mp4", MediaKind.VIDEO)
        show()
        waitFor("a.mp4")

        showOnly("폴더")

        waitFor("폴더 즐겨찾기가 없습니다")
        showOnly("동영상")
        waitFor("a.mp4")
    }

    @Test
    fun noFavorites_explainsHowToAddOne() {
        fixture.file("plain.mp4")

        show()

        waitFor("즐겨찾기가 없습니다", "다른 탭에서 파일이나 폴더를 길게 눌러 고른 뒤 ‘즐겨찾기’를 누르면 여기에 모입니다.")
        compose.onNodeWithText("선택").assertDoesNotExist()
    }

    @Test
    fun withoutStorageAccess_asksForItInsteadOfSayingThereIsNothing() {
        fixture.favorite("a.mp4", MediaKind.VIDEO)

        show(granted = false)

        waitFor("저장소 접근 권한이 필요합니다", "권한 허용")
        compose.onNodeWithText("a.mp4").assertDoesNotExist()
    }

    @Test
    fun file_opensWithAQueueOfItsOwnKind() {
        val clips = listOf("a.mp4", "b.mkv").map { fixture.favorite(it, MediaKind.VIDEO) }
        val photo = fixture.favorite("photo.jpg", MediaKind.IMAGE)
        fixture.favorite("song.mp3", MediaKind.AUDIO)
        show()
        waitFor("b.mkv", "photo.jpg")

        compose.onNodeWithText("b.mkv").performClick()
        compose.onNodeWithText("photo.jpg").performClick()

        val videos = clips.map { OpenRequest.Video(it.path) }
        val image = OpenRequest.File(FileOperationSource.Local(photo))
        assertEquals(listOf(OpenSlot(videos[1], videos), OpenSlot(image, listOf(image))), navigator.opened)
    }

    @Test
    fun fileWhoseNameDoesNotTellItsViewer_opensInTheViewerOfItsKind() {
        val drama = fixture.favorite("drama.zip", MediaKind.AUDIO)
        show()
        waitFor("drama.zip")

        compose.onNodeWithText("drama.zip").performClick()

        assertEquals(OpenRequest.File(FileOperationSource.Local(drama), ViewerKind.AUDIO), navigator.opened.single().request)
    }

    @Test
    fun trackInAZip_isShownWithTheZipItIsInAndPlaysWithTheOtherSounds() {
        val zip = fixture.zip("voice/work.zip", "disc 1/01.mp3" to "one", "disc 1/02.mp3" to "two")
        fixture.favoriteInZip(zip, "disc 1/01.mp3", "one")
        val song = fixture.favorite("Music/song.mp3", MediaKind.AUDIO)
        show()
        waitFor("01.mp3", "voice/work.zip/disc 1", "song.mp3", "음성 2개")
        compose.onNodeWithText("02.mp3").assertDoesNotExist()

        compose.onNodeWithText("01.mp3").performClick()

        val track = OpenRequest.File(FileOperationSource.Archived(zip, "disc 1/01.mp3"))
        assertEquals(listOf(OpenSlot(track, listOf(track, OpenRequest.File(FileOperationSource.Local(song))))), navigator.opened)
    }

    @Test
    fun trackWhoseZipIsAlsoAFavorite_isNotQueuedWithTheZip() {
        val zip = fixture.zip("work.zip", "01.mp3" to "one")
        fixture.favoriteInZip(zip, "01.mp3", "one")
        fixture.identify(zip, "whole work")
        fixture.setFavorite("whole work", MediaKind.AUDIO, true)
        show()
        waitFor("01.mp3", "음성 2개")

        compose.onNode(hasText("01.mp3")).performClick()
        compose.onAllNodes(hasText("work.zip") and hasClickAction()).filterToOne(!hasText("01.mp3")).performClick()

        val track = OpenRequest.File(FileOperationSource.Archived(zip, "01.mp3"))
        val work = OpenRequest.File(FileOperationSource.Local(zip), ViewerKind.AUDIO)
        assertEquals(listOf(OpenSlot(track, listOf(track)), OpenSlot(work, listOf(track))), navigator.opened)
    }

    @Test
    fun trackInALockedZip_opensTheZipInTheFilesTabWhichAsksForThePassword() {
        val zip = fixture.zip("locked.zip", "01.mp3" to "one", password = "1234")
        fixture.favoriteInZip(zip, "01.mp3", "one")
        val song = fixture.favorite("song.mp3", MediaKind.AUDIO)
        show()
        waitFor("01.mp3", "song.mp3")

        compose.onNodeWithText("01.mp3").performClick()
        assertEquals(FileOperationSource.Local(zip), navigator.browsing)
        compose.onNodeWithText("song.mp3").performClick()

        val request = OpenRequest.File(FileOperationSource.Local(song))
        assertEquals(listOf(OpenSlot(request, listOf(request))), navigator.opened)
    }

    @Test
    fun trackInALockedZip_isLeftOutOfTheSelectionThatNeedsItsBytes() {
        fixture.favoriteInZip(fixture.zip("locked.zip", "01.mp3" to "one", password = "1234"), "01.mp3", "one")
        val open = fixture.zip("open.zip", "02.mp3" to "two")
        fixture.favoriteInZip(open, "02.mp3", "two")
        val song = fixture.favorite("song.mp3", MediaKind.AUDIO)
        show()
        waitFor("01.mp3", "02.mp3", "song.mp3")

        select("01.mp3")
        assertFalse(operations.selectionMode.value)
        compose.onNodeWithText("선택").performClick()
        compose.onNodeWithText("01.mp3").performClick()
        assertEquals(emptyList<FileOperationSource>(), operations.selected.value)
        selectAll()

        assertEquals(listOf(FileOperationSource.Archived(open, "02.mp3"), FileOperationSource.Local(song)), operations.selected.value)
        assertEquals(null, navigator.browsing)
    }

    @Test
    fun zipsThatDidNotChange_areReadOnce() {
        (1..6).forEach { fixture.favoriteInZip(fixture.zip("$it.zip", "0$it.mp3" to "track $it"), "0$it.mp3", "track $it") }
        val song = fixture.favorite("song.mp3", MediaKind.AUDIO)
        show()
        waitFor("01.mp3", "06.mp3", song.name)

        unfavorite("song.mp3")
        waitGone("song.mp3")
        compose.runOnUiThread { operations.filesChanged() }
        fixture.zip("6.zip", "other.mp3" to "something else")
        compose.runOnUiThread { operations.filesChanged() }
        waitGone("06.mp3")

        assertEquals((1..6).map { "$it.zip" } + "6.zip", read.sorted())
    }

    @Test
    fun trackReplacedByOneOfTheSameSize_isHidden() {
        val zip = fixture.zip("work.zip", "01.mp3" to "one", "02.mp3" to "two")
        fixture.favoriteInZip(zip, "01.mp3", "one")
        fixture.favoriteInZip(zip, "02.mp3", "two")
        fixture.zip("work.zip", "01.mp3" to "ONE", "02.mp3" to "two")

        show()

        waitFor("02.mp3")
        assertEquals(0, count("01.mp3"))
    }

    @Test
    fun trackThatLeftItsZip_isHidden() {
        val zip = fixture.zip("work.zip", "01.mp3" to "one", "02.mp3" to "two", "03.mp3" to "three")
        fixture.favoriteInZip(zip, "01.mp3", "one")
        fixture.favoriteInZip(zip, "02.mp3", "two")
        fixture.favoriteInZip(zip, "03.mp3", "three")
        show()
        waitFor("01.mp3", "02.mp3", "03.mp3")

        fixture.zip("work.zip", "02.mp3" to "other content", "03.mp3" to "three")
        compose.runOnUiThread { operations.filesChanged() }

        waitGone("01.mp3", "02.mp3")
        waitFor("03.mp3")

        zip.delete()
        compose.runOnUiThread { operations.filesChanged() }
        waitFor("즐겨찾기가 없습니다")
    }

    @Test
    fun heartOfATrackInAZip_removesItAndUndoBringsItBack() {
        val zip = fixture.zip("work.zip", "01.mp3" to "one")
        fixture.favoriteInZip(zip, "01.mp3", "one")
        fixture.favorite("song.mp3", MediaKind.AUDIO)
        show()
        waitFor("01.mp3")

        unfavorite("01.mp3")
        waitGone("01.mp3")

        compose.onNodeWithText("실행 취소").performClick()
        waitFor("01.mp3")
    }

    @Test
    fun trackDeletedFromItsZip_leavesTheListAndTheZip() {
        val zip = fixture.zip("work.zip", "01.mp3" to "one", "02.mp3" to "two")
        fixture.favoriteInZip(zip, "01.mp3", "one")
        fixture.favoriteInZip(zip, "02.mp3", "two")
        show()
        waitFor("01.mp3", "02.mp3")
        select("01.mp3")

        runBarAction("파일 삭제")

        waitGone("01.mp3")
        waitFor("02.mp3", "선택")
        assertEquals(listOf("02.mp3"), runBlocking { ArchiveRepository().list(zip) }.entries.map { it.path })
    }

    @Test
    fun folder_isShownInTheFilesTab() {
        val album = fixture.favoriteFolder("Pictures/album")
        show()
        waitFor("album", "Pictures")

        compose.onNodeWithText("album").performClick()

        assertEquals(FileOperationSource.Local(album), navigator.browsing)
        assertEquals(emptyList<OpenSlot<OpenRequest>>(), navigator.opened)
    }

    @Test
    fun heart_removesTheItemAndUndoBringsItBack() {
        val clip = fixture.favorite("a.mp4", MediaKind.VIDEO)
        val album = fixture.favoriteFolder("album")
        show()
        waitFor("a.mp4", "album")

        unfavorite("album")
        waitGone("album")
        waitFor("1개를 즐겨찾기에서 뺐습니다")
        assertEquals(setOf(clip.path), fixture.favoritePaths())

        unfavorite("a.mp4")
        waitGone("a.mp4")
        waitFor("2개를 즐겨찾기에서 뺐습니다")
        assertEquals(emptySet<String>(), fixture.favoritePaths())

        compose.onNodeWithText("실행 취소").performClick()
        waitFor("a.mp4", "album")
        assertEquals(setOf(clip.path, album.path), fixture.favoritePaths())
    }

    @Test
    fun heartOfACopy_removesEveryCopyOfTheSameContent() {
        fixture.favorite("a.mp4", MediaKind.VIDEO, content = "same")
        fixture.file("copy.mp4", content = "same")
        fixture.favorite("other.mp4", MediaKind.VIDEO)
        show()
        waitFor("a.mp4", "copy.mp4", "other.mp4")

        unfavorite("copy.mp4")

        waitGone("a.mp4", "copy.mp4")
        waitFor("other.mp4")
    }

    @Test
    fun goneFile_isHiddenButStaysAFavoriteForItsReturn() {
        val clip = fixture.favorite("a.mp4", MediaKind.VIDEO)
        fixture.favorite("b.mp4", MediaKind.VIDEO)
        clip.delete()
        show()
        waitFor("b.mp4", "동영상 1개")
        assertTrue(clip.path in fixture.favoritePaths())

        clip.writeText("a.mp4")
        compose.runOnUiThread { operations.filesChanged() }

        waitFor("a.mp4", "b.mp4", "동영상 2개")
    }

    @Test
    fun fileDeletedByAnotherApp_isGoneAfterReturning() {
        val clip = fixture.favorite("a.mp4", MediaKind.VIDEO)
        fixture.favorite("b.mp4", MediaKind.VIDEO)
        show()
        waitFor("a.mp4", "b.mp4")

        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        clip.delete()
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        waitGone("a.mp4")
        waitFor("b.mp4")
    }

    @Test
    fun folderOnACard_namesTheCardAndLeavesWithIt() {
        val card = StorageVolume("SD 카드", File(folder.root, "card").apply { mkdirs() })
        fixture.volumes.value = listOf(card)
        fixture.favoriteFolder("card/Music/album")
        fixture.favorite("a.mp4", MediaKind.VIDEO)
        show()
        waitFor("album", "SD 카드/Music")

        card.root.deleteRecursively()
        fixture.volumes.value = emptyList()

        waitGone("album")
        waitFor("a.mp4")
    }

    @Test
    fun alias_isShownInsteadOfTheFileName() {
        fixture.favorite("VID_0001.mp4", MediaKind.VIDEO)
        runBlocking { fixture.infos.setAlias("VID_0001.mp4", "제주 바다") }

        show()

        waitFor("제주 바다")
        compose.onNodeWithText("VID_0001.mp4").assertDoesNotExist()
    }

    @Test
    fun filesOnTheDevice_getTheirInformationBackAfterAMove() {
        fixture.onDevice = listOf(
            MediaEntry("content://1", "/moved.mp4", "moved.mp4", MediaKind.VIDEO, null, dateModifiedSeconds = 7, durationMs = null, sizeBytes = 42),
            MediaEntry("content://2", null, "unknown.mp3", MediaKind.AUDIO, null, dateModifiedSeconds = 7, durationMs = null),
        )

        show()

        compose.waitRunningMain(TIMEOUT_MS) { listOf(FileStamp("/moved.mp4", size = 42, mtimeMs = 7_000)) in fixture.infos.reconciled }
    }

    @Test
    fun selection_dropsAnItemThatIsNoLongerShown() {
        val kept = fixture.favorite("a.mp4", MediaKind.VIDEO)
        fixture.favorite("b.mp4", MediaKind.VIDEO)
        show()
        waitFor("a.mp4", "b.mp4")
        select("a.mp4")
        compose.onNodeWithText("b.mp4").performClick()
        waitFor("선택 해제 (2)")

        fixture.setFavorite("b.mp4", MediaKind.VIDEO, favorite = false)
        waitFor("선택 해제 (1)")
        assertEquals(listOf(FileOperationSource.Local(kept)), operations.selected.value)

        fixture.setFavorite("a.mp4", MediaKind.VIDEO, favorite = false)
        waitFor("즐겨찾기가 없습니다")
        compose.waitRunningMain(TIMEOUT_MS) { !operations.selectionMode.value }
    }

    @Test
    fun selectAll_takesOnlyTheKindThatIsShown() {
        fixture.favorite("a.mp4", MediaKind.VIDEO)
        val song = fixture.favorite("song.mp3", MediaKind.AUDIO)
        show()
        waitFor("a.mp4", "song.mp3")
        showOnly("음성")
        waitGone("a.mp4")

        compose.onNodeWithText("선택").performClick()
        selectAll()

        assertEquals(listOf(FileOperationSource.Local(song)), operations.selected.value)
    }

    @Test
    fun selectionOfAnotherTab_endsWhenTheTabOpens() {
        val clip = fixture.favorite("a.mp4", MediaKind.VIDEO)
        compose.runOnUiThread { operations.beginSelection(FileOperationSource.Local(clip)) }

        show()

        waitFor("a.mp4", "선택")
        assertFalse(operations.selectionMode.value)
    }

    @Test
    fun back_whileSelecting_endsTheSelection() {
        fixture.favorite("a.mp4", MediaKind.VIDEO)
        show()
        waitFor("a.mp4")
        select("a.mp4")
        waitFor("선택 해제 (1)")

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

        waitFor("a.mp4", "선택")
        assertFalse(compose.activity.isFinishing)
    }

    @Test
    fun deletedSelection_leavesTheListAndReturnsFromTheTrash() {
        val clip = fixture.favorite("a.mp4", MediaKind.VIDEO)
        fixture.favorite("b.mp4", MediaKind.VIDEO)
        show()
        waitFor("a.mp4", "b.mp4")
        select("a.mp4")

        runBarAction("파일 삭제")
        waitGone("a.mp4")
        waitFor("b.mp4", "선택")
        assertFalse(clip.exists())

        compose.waitRunningMain(TIMEOUT_MS) { operations.shellUndoableTrash.value.isNotEmpty() && !operations.busy.value }
        compose.runOnUiThread { operations.undoTrash(operations.shellUndoableTrash.value, inShell = true) }
        waitFor("a.mp4", "b.mp4")
    }

    @Test
    fun zip_ofSeveralItemsIsNamedAfterTheTabAndWrittenWhereTheDialogSays() {
        fixture.favorite("Movies/a.mp4", MediaKind.VIDEO)
        fixture.favorite("Movies/b.mp4", MediaKind.VIDEO)
        show()
        waitFor("a.mp4", "b.mp4")
        select("a.mp4")
        compose.onNodeWithText("b.mp4").performClick()

        runBarAction("ZIP")
        waitFor("즐겨찾기.zip", "${folder.root.path}에 저장됩니다")
        compose.onNodeWithTag(NAME_FIELD_TAG).performTextReplacement(" ")
        compose.onNodeWithText("만들기").performClick()
        waitFor("이름을 입력하세요")

        compose.onNodeWithTag(NAME_FIELD_TAG).performTextReplacement("trip")
        compose.onNodeWithText("만들기").performClick()

        compose.waitRunningMain(TIMEOUT_MS) { File(folder.root, "trip.zip").length() > 0 && !operations.busy.value }
        waitGone("ZIP 만들기")
    }
}
