package com.doggy.clip_manager.ui

import android.app.Application
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.IntentCompat
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenState
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.ui.ViewerFrame
import com.doggy.clip_manager.core.ui.ViewerState
import com.doggy.clip_manager.ui.fakes.PhotoRowsProvider
import com.doggy.clip_manager.ui.fakes.SharedFilesProvider
import java.io.File
import java.util.concurrent.CountDownLatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ViewerFileActionsHostTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()
    private var trashClock: () -> Long = System::currentTimeMillis
    private val operations by lazy {
        OperationViewModel(FileOperationRepository(app, archives), TrashRepository(app, archives) { trashClock() })
    }
    private val navigator = ShellNavigator(
        tab = mutableStateOf(TabKey.Tab("files")),
        settingsTarget = mutableStateOf(null),
        open = mutableStateOf(OpenState()),
        fullscreen = mutableStateOf(false),
        pendingBrowse = mutableStateOf(null),
    )

    private fun photo(name: String, byte: Byte): OpenRequest.File =
        OpenRequest.File(FileOperationSource.Local(tempFolder.newFile(name).apply { writeBytes(byteArrayOf(byte)) }))

    private val OpenRequest.file: File get() = ((this as OpenRequest.File).source as FileOperationSource.Local).file

    private fun showOpenViewer() {
        composeTestRule.setContent {
            ViewerFileActionsHost(navigator.openState.current, navigator = navigator, operations = operations) {
                ViewerFrame(ViewerState.Ready(Unit), onClose = navigator::closeOverlay) {}
            }
        }
    }

    private fun choose(label: String) {
        composeTestRule.onNodeWithContentDescription("파일 메뉴").performClick()
        composeTestRule.onNodeWithText(label).performClick()
        composeTestRule.waitForIdle()
    }

    private fun handedOff(): Intent {
        composeTestRule.waitRunningMain(IO_TIMEOUT_MS) { shadowOf(app).peekNextStartedActivity() != null }
        val chooser = checkNotNull(shadowOf(app).nextStartedActivity)
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        return checkNotNull(IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java))
    }

    private fun Intent.stream(): Uri = checkNotNull(IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java))

    private fun read(uri: Uri): List<Byte> = checkNotNull(app.contentResolver.openInputStream(uri)).use { it.readBytes().toList() }

    private fun awaitDeleted(file: File) {
        composeTestRule.waitRunningMain(IO_TIMEOUT_MS) { !file.exists() && !operations.busy.value }
    }

    @Test
    fun share_handsTheOpenFileToAChooser_forFileVideoAndImageRequests() {
        val file = photo("a.jpg", 1)
        val video = OpenRequest.Video(tempFolder.newFile("b.mp4").apply { writeBytes(byteArrayOf(2)) }.absolutePath)
        val photoValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "IMG_0007.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
        }
        val image = OpenRequest.Image(checkNotNull(app.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, photoValues)).toString())
        var request by mutableStateOf<OpenRequest>(file)
        composeTestRule.setContent {
            ViewerFileActionsHost(request, navigator = navigator, operations = operations) {
                ViewerFrame(ViewerState.Ready(Unit), onClose = {}) {}
            }
        }

        choose("공유")
        val sharedFile = handedOff()
        request = video
        choose("공유")
        val sharedVideo = handedOff()
        request = image
        choose("공유")
        val sharedImage = handedOff()

        assertEquals(Intent.ACTION_SEND, sharedFile.action)
        assertEquals("image/jpeg", sharedFile.type)
        assertEquals(listOf<Byte>(1), read(sharedFile.stream()))
        assertEquals("video/mp4", sharedVideo.type)
        assertEquals(listOf<Byte>(2), read(sharedVideo.stream()))
        assertEquals(Uri.parse(image.uri), sharedImage.stream())
        assertEquals("image/jpeg", sharedImage.type)
    }

    @Test
    fun openWith_viewsTheOpenFileInAnotherApp() {
        val book = OpenRequest.File(FileOperationSource.Local(tempFolder.newFile("manual.pdf").apply { writeBytes(byteArrayOf(5)) }))
        navigator.open(book, listOf(book))
        showOpenViewer()

        choose("다른 앱으로 열기")

        val viewed = handedOff()
        assertEquals(Intent.ACTION_VIEW, viewed.action)
        assertEquals("application/pdf", viewed.type)
        assertEquals(listOf<Byte>(5), read(checkNotNull(viewed.data)))
    }

    @Test
    fun delete_movesTheOpenFileToTrash_andShowsTheNextOneInTheQueue() {
        val a = photo("a.jpg", 1)
        val b = photo("b.jpg", 2)
        val c = photo("c.jpg", 3)
        navigator.open(b, listOf(a, b, c))
        showOpenViewer()

        choose("삭제")
        awaitDeleted(b.file)

        assertEquals(c, navigator.openState.overlay)
        assertEquals(listOf(a, c), navigator.openState.overlaySlot?.queue)
        assertEquals(listOf("b.jpg"), operations.shellUndoableTrash.value.map { it.name })
    }

    @Test
    fun delete_offersUndo_whenTrashingFinishesAfterTheTap() {
        val tapSettled = CountDownLatch(1)
        trashClock = { tapSettled.await(); System.currentTimeMillis() }
        val a = photo("a.jpg", 1)
        val b = photo("b.jpg", 2)
        navigator.open(b, listOf(a, b))
        showOpenViewer()

        choose("삭제")
        tapSettled.countDown()
        awaitDeleted(b.file)

        assertEquals(listOf("b.jpg"), operations.shellUndoableTrash.value.map { it.name })
    }

    @Test
    fun delete_whileAnotherJobRuns_keepsTheFileOpenAndSaysWhyOverTheViewer() {
        val otherJobGoesOn = CountDownLatch(1)
        trashClock = { otherJobGoesOn.await(); System.currentTimeMillis() }
        val held = tempFolder.newFile("held.jpg")
        val a = photo("a.jpg", 1)
        val b = photo("b.jpg", 2)
        navigator.open(b, listOf(a, b))
        showOpenViewer()
        operations.delete(listOf(FileOperationSource.Local(held)))
        composeTestRule.waitRunningMain(IO_TIMEOUT_MS) { operations.busy.value }

        choose("삭제")
        composeTestRule.waitRunningMain(IO_TIMEOUT_MS) { operations.shellMessage.value != null }

        assertEquals("다른 작업이 끝난 뒤에 다시 하세요", operations.shellMessage.value)
        assertEquals(b, navigator.openState.overlay)
        assertEquals(listOf(a, b), navigator.openState.overlaySlot?.queue)
        otherJobGoesOn.countDown()
        awaitDeleted(held)
        assertTrue(b.file.exists())
    }

    @Test
    fun delete_ofAFileAnotherAppSharedReadOnly_keepsItOpenAndSaysWhyOverTheViewer() {
        Robolectric.buildContentProvider(SharedFilesProvider::class.java).create(SharedFilesProvider.AUTHORITY)
        val uri = SharedFilesProvider.share("invoice.pdf", "application/pdf", byteArrayOf(4))
        val shared = OpenRequest.File(FileOperationSource.Content(uri.toString(), "invoice.pdf"))
        navigator.open(shared)
        showOpenViewer()

        choose("삭제")
        composeTestRule.waitRunningMain(IO_TIMEOUT_MS) { operations.shellMessage.value != null && !operations.busy.value }

        assertEquals("이 파일을 보낸 앱이 삭제를 허용하지 않습니다", operations.shellMessage.value)
        assertEquals(shared, navigator.openState.overlay)
        composeTestRule.onNodeWithContentDescription("파일 메뉴").assertExists()
        assertEquals(listOf<Byte>(4), read(uri))
        assertTrue(operations.shellUndoableTrash.value.isEmpty())
        SharedFilesProvider.revokeAll()
    }

    @Test
    fun delete_ofAFileRenamedAwayMeanwhile_keepsItOpenAndSaysWhyOverTheViewer() {
        val a = photo("a.jpg", 1)
        val b = photo("b.jpg", 2)
        navigator.open(b, listOf(a, b))
        showOpenViewer()
        check(b.file.renameTo(File(tempFolder.root, "b-renamed.jpg")))

        choose("삭제")
        composeTestRule.waitRunningMain(IO_TIMEOUT_MS) { operations.shellMessage.value != null && !operations.busy.value }

        assertEquals("파일을 찾을 수 없습니다", operations.shellMessage.value)
        assertEquals(b, navigator.openState.overlay)
        assertEquals(listOf(a, b), navigator.openState.overlaySlot?.queue)
    }

    @Test
    fun delete_ofTheLastFileInTheQueue_showsThePreviousOne() {
        val a = photo("a.jpg", 1)
        val b = photo("b.jpg", 2)
        navigator.open(b, listOf(a, b))
        showOpenViewer()

        choose("삭제")
        awaitDeleted(b.file)

        assertEquals(a, navigator.openState.overlay)
        assertEquals(listOf(a), navigator.openState.overlaySlot?.queue)
    }

    @Test
    fun delete_ofTheOnlyFile_closesTheViewer() {
        val a = photo("a.jpg", 1)
        navigator.open(a, listOf(a))
        showOpenViewer()

        choose("삭제")
        awaitDeleted(a.file)

        assertNull(navigator.openState.overlay)
        composeTestRule.onNodeWithContentDescription("파일 메뉴").assertDoesNotExist()
    }

    @Test
    fun delete_ofAPhotoFromTheImagesTab_trashesItsFileAndUndoPutsItBack() {
        PhotoRowsProvider.clear()
        Robolectric.buildContentProvider(PhotoRowsProvider::class.java).create(PhotoRowsProvider.AUTHORITY)
        val file = tempFolder.newFile("IMG_0001.jpg").apply { writeBytes(byteArrayOf(9)) }
        val photo = OpenRequest.Image(PhotoRowsProvider.add(file).toString())
        navigator.open(photo, listOf(photo))
        showOpenViewer()

        choose("삭제")
        composeTestRule.waitRunningMain(IO_TIMEOUT_MS) { operations.shellUndoableTrash.value.isNotEmpty() }
        assertFalse(file.exists())
        operations.undoTrash(operations.shellUndoableTrash.value)
        composeTestRule.waitRunningMain(IO_TIMEOUT_MS) { file.exists() && !operations.busy.value }

        assertEquals(listOf<Byte>(9), file.readBytes().toList())
        PhotoRowsProvider.clear()
    }

    @Test
    fun delete_ofTheOnlyVideo_closesItAndLeavesFullscreen() {
        val clip = OpenRequest.Video(tempFolder.newFile("clip.mp4").apply { writeBytes(byteArrayOf(4)) }.absolutePath)
        navigator.open(clip, listOf(clip))
        navigator.setFullscreen(true)
        showOpenViewer()

        choose("삭제")
        awaitDeleted(File(clip.path))

        assertNull(navigator.openState.video)
        assertFalse(navigator.isFullscreen)
    }
}

private const val IO_TIMEOUT_MS = 5_000L
