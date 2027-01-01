package com.doggy.clip_manager.feature.imageviewer

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.junit4.StateRestorationTester
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.LabelName
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.TagGender
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SaveTurnTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val fixture = ImageViewerFixture(knowsFilesByContent = true)

    private val navigator = fixture.navigator

    private fun photo(name: String, orientation: Int = ExifInterface.ORIENTATION_NORMAL) =
        File(temp.root, name).apply { writeBytes(cameraPhoto(orientation)) }

    private fun File.request() = OpenRequest.File(FileOperationSource.Local(this))

    private fun show(request: OpenRequest, name: String, queue: List<OpenRequest> = emptyList()) {
        navigator.open(request, queue)
        composeTestRule.setContent { fixture.Viewer() }
        await(hasContentDescription(name))
    }

    private fun await(matcher: SemanticsMatcher) = composeTestRule.waitUntilAtLeastOneExists(matcher, 5_000)

    private fun turn() = composeTestRule.onNodeWithContentDescription("회전").performClick()

    private fun save() {
        await(hasText(SAVE))
        composeTestRule.onNodeWithText(SAVE).performClick()
    }

    private fun awaitMessage(text: String) {
        composeTestRule.waitRunningMain(5_000) { fixture.messages.isNotEmpty() }
        assertEquals(listOf(text), fixture.messages)
        composeTestRule.waitForIdle()
    }

    private fun assertSaveIsNotOffered() = composeTestRule.onNodeWithText(SAVE).assertDoesNotExist()

    private fun orientationOf(file: File) = ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, -1)

    private fun isPortrait(name: String): Boolean {
        await(hasContentDescription(name))
        val pixels = composeTestRule.pixelsOf(name)
        val painted = pixels.positions().filter { (x, y) -> isColourful(pixels.getPixel(x, y)) }
        return painted.maxOf { it.second } - painted.minOf { it.second } > painted.maxOf { it.first } - painted.minOf { it.first }
    }

    private fun isColourful(pixel: Int): Boolean {
        val channels = listOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
        return channels.max() - channels.min() > 120
    }

    @Test
    fun save_isOfferedOnlyWhileThePhotoIsTurned() {
        show(photo("a.jpg").request(), "a.jpg")
        await(hasContentDescription(FAVORITE) and isEnabled())
        assertSaveIsNotOffered()

        turn()
        await(hasText(SAVE) and isEnabled())

        repeat(3) { turn() }
        composeTestRule.waitForIdle()
        assertSaveIsNotOffered()
    }

    @Test
    fun aSavedTurn_isInTheFile_andStaysOnScreenWithoutASaveButton() {
        val a = photo("a.jpg")
        val b = photo("b.jpg")
        show(a.request(), "a.jpg", listOf(a.request(), b.request()))
        assertEquals(false, isPortrait("a.jpg"))

        turn()
        save()
        awaitMessage(SAVED)

        assertEquals(ExifInterface.ORIENTATION_ROTATE_90, orientationOf(a))
        assertSaveIsNotOffered()
        assertEquals(true, isPortrait("a.jpg"))

        composeTestRule.onNodeWithContentDescription("a.jpg").performTouchInput { swipeLeft() }
        await(hasText("b.jpg"))
        composeTestRule.onNodeWithContentDescription("b.jpg").performTouchInput { swipeRight() }
        await(hasText("a.jpg"))
        assertEquals(true, isPortrait("a.jpg"))
    }

    @Test
    fun aSecondSave_turnsOnFromTheFirst() {
        val a = photo("a.jpg", ExifInterface.ORIENTATION_FLIP_HORIZONTAL)
        show(a.request(), "a.jpg")
        turn()
        save()
        awaitMessage(SAVED)
        fixture.messages.clear()

        turn()
        save()
        awaitMessage(SAVED)

        assertEquals(ExifInterface.ORIENTATION_FLIP_VERTICAL, orientationOf(a))
    }

    @Test
    fun favoriteAndTags_stillBelongToTheSavedPhoto() {
        val a = photo("a.jpg")
        val before = contentFingerprintOf(a)
        runBlocking {
            val sea = fixture.tags.create(MediaKind.IMAGE, requireNotNull(LabelName.parse("바다")), TagGender.NONE)
            fixture.tags.attach(listOf(before), listOf(sea.id))
        }
        show(a.request(), "a.jpg")
        await(hasContentDescription(FAVORITE) and isEnabled())
        composeTestRule.onNodeWithContentDescription(FAVORITE).performClick()
        await(hasContentDescription(FAVORITE) and isOn())

        turn()
        save()
        awaitMessage(SAVED)

        await(hasContentDescription(FAVORITE) and isOn() and isEnabled())
        val after = contentFingerprintOf(a)
        assertNotEquals(before, after)
        val info = runBlocking { fixture.fileInfo.observe(after).first() }
        assertTrue(info.favorite)
        assertEquals(listOf("바다"), info.tags.map { it.name })
    }

    @Test
    fun aPhotoThatTheMediaStoreRenumbers_staysOpenInItsPlace() {
        val a = photo("a.jpg")
        val b = photo("b.jpg")
        val photos = Robolectric.buildContentProvider(NumberedPhotoProvider::class.java).create(NumberedPhotoProvider.AUTHORITY).get()
        photos.files += mapOf(1L to a, 2L to b)
        fixture.onRefresh = { photo ->
            photos.files.entries.removeIf { it.value == photo }
            photos.files[7L] = photo
        }
        show(NumberedPhotoProvider.request(1), "a.jpg", listOf(NumberedPhotoProvider.request(1), NumberedPhotoProvider.request(2)))

        turn()
        save()
        awaitMessage(SAVED)

        assertEquals(NumberedPhotoProvider.request(7), navigator.openState.overlay)
        assertEquals(listOf(NumberedPhotoProvider.request(7), NumberedPhotoProvider.request(2)), navigator.openState.overlaySlot?.queue)
        assertEquals(true, isPortrait("a.jpg"))
        assertSaveIsNotOffered()
    }

    @Test
    fun aPhotoThatTheMediaStoreLoses_staysOpenByItsFile() {
        val a = photo("a.jpg")
        val photos = Robolectric.buildContentProvider(NumberedPhotoProvider::class.java).create(NumberedPhotoProvider.AUTHORITY).get()
        photos.files += 1L to a
        fixture.onRefresh = { photos.files.clear() }
        show(NumberedPhotoProvider.request(1), "a.jpg")

        turn()
        save()
        awaitMessage(SAVED)

        assertEquals(a.request(), navigator.openState.overlay)
        assertEquals(true, isPortrait("a.jpg"))
    }

    @Test
    fun aFailedSave_saysSo_andKeepsTheTurnForAnotherTry() {
        val a = photo("a.jpg")
        val original = a.readBytes()
        fixture.saver = RotationSaver(composeTestRule.activity, ::FileOutputStream) { _, _ -> false }
        show(a.request(), "a.jpg")

        turn()
        save()
        awaitMessage("회전을 저장하지 못했습니다. 원본은 그대로입니다")

        assertArrayEquals(original, a.readBytes())
        await(hasText(SAVE) and isEnabled())
        assertEquals(true, isPortrait("a.jpg"))
    }

    @Test
    fun anUnsavedTurn_survivesTheScreenBeingRecreated() {
        navigator.open(photo("a.jpg").request())
        val recreation = StateRestorationTester(composeTestRule)
        recreation.setContent { fixture.Viewer() }
        await(hasContentDescription("a.jpg"))
        turn()
        await(hasText(SAVE))

        recreation.emulateSavedInstanceStateRestore()

        await(hasText(SAVE) and isEnabled())
        assertEquals(true, isPortrait("a.jpg"))
    }

    @Test
    fun aPictureThatIsNoJpeg_offersNoSave_whateverItsName() {
        val request = pngFile(temp.root, "drawing.jpg", 300, 200)
        show(request, "drawing.jpg")

        assertATurnCannotBeSaved()
    }

    @Test
    fun aPhotoInsideAnArchive_offersNoSave() {
        val archive = temp.newFile("album.zip")
        ZipOutputStream(archive.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("inside.jpg"))
            zip.write(cameraPhoto(ExifInterface.ORIENTATION_NORMAL))
        }
        show(OpenRequest.File(FileOperationSource.Archived(archive, "inside.jpg")), "inside.jpg")

        turn()
        await(hasText("inside.jpg"))
        composeTestRule.waitForIdle()

        assertSaveIsNotOffered()
    }

    @Test
    fun aPhotoHandedOverByAnotherApp_offersNoSave() {
        val photos = Robolectric.buildContentProvider(NumberedPhotoProvider::class.java).create(NumberedPhotoProvider.AUTHORITY).get()
        photos.files += 1L to photo("a.jpg")
        show(OpenRequest.File(FileOperationSource.Content(NumberedPhotoProvider.request(1).uri, "a.jpg")), "a.jpg")

        assertATurnCannotBeSaved()
    }

    private fun assertATurnCannotBeSaved() {
        await(hasContentDescription(FAVORITE) and isEnabled())
        turn()
        composeTestRule.waitForIdle()
        assertSaveIsNotOffered()
    }

    private companion object {
        const val SAVE = "회전 저장"
        const val SAVED = "회전을 저장했습니다"
        const val FAVORITE = "즐겨찾기"
    }
}

class NumberedPhotoProvider : ContentProvider() {
    val files = mutableMapOf<Long, File>()

    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor {
        val columns = projection ?: arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATA)
        val id = uri.lastPathSegment?.toLongOrNull()
        val rows = files.filter { (number, file) -> if (id != null) number == id else file.path == args?.singleOrNull() }
        return MatrixCursor(columns).apply {
            for ((number, file) in rows) {
                addRow(
                    columns.map {
                        when (it) {
                            MediaStore.MediaColumns._ID -> number
                            MediaStore.MediaColumns.DATA -> file.path
                            else -> file.name
                        }
                    },
                )
            }
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
        ParcelFileDescriptor.open(files.getValue(ContentUris.parseId(uri)), ParcelFileDescriptor.MODE_READ_ONLY)

    override fun getType(uri: Uri): String = "image/jpeg"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0

    companion object {
        const val AUTHORITY = "com.doggy.clip_manager.test.numbered"

        fun request(id: Long) = OpenRequest.Image("content://$AUTHORITY/images/$id")
    }
}
