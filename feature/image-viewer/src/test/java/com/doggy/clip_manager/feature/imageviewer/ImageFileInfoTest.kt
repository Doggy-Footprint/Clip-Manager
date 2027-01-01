package com.doggy.clip_manager.feature.imageviewer

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isNotEnabled
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.junit4.StateRestorationTester
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.doggy.clip_manager.core.extension.FileInfoEditor
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.Favorite
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaKind
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
class ImageFileInfoTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val fixture = ImageViewerFixture()

    private object PathEditor : FileInfoEditor {
        @Composable
        override fun Content(path: String, kind: MediaKind, onDismiss: () -> Unit) {
            TextButton(onClick = onDismiss) { Text("$kind ${path.substringAfterLast('/')}") }
        }
    }

    private fun images(vararg names: String): List<OpenRequest.File> = names.map { name ->
        pngFile(tempFolder.root, name, 300, 200).also { fixture.readable((it.source as FileOperationSource.Local).file.path, "print of $name") }
    }

    private fun show(request: OpenRequest, queue: List<OpenRequest> = emptyList(), editor: FileInfoEditor? = PathEditor) {
        fixture.navigator.open(request, queue)
        composeTestRule.setContent { fixture.Viewer(editor = editor) }
    }

    private fun swipeToNext(from: String, to: String) {
        awaitPicture(from).performTouchInput { swipeLeft() }
        awaitTitle(to)
    }

    private fun swipeToPrevious(from: String, to: String) {
        awaitPicture(from).performTouchInput { swipeRight() }
        awaitTitle(to)
    }

    private fun awaitPicture(name: String): SemanticsNodeInteraction {
        composeTestRule.waitUntilAtLeastOneExists(hasContentDescription(name), 5_000)
        return composeTestRule.onNodeWithContentDescription(name)
    }

    private fun awaitTitle(title: String) = composeTestRule.waitUntilAtLeastOneExists(hasText(title), 5_000)

    private fun awaitFavorite(on: Boolean) =
        composeTestRule.waitUntilAtLeastOneExists(hasContentDescription(FAVORITE) and isEnabled() and (if (on) isOn() else isOff()), 5_000)

    private fun toggleFavorite() = composeTestRule.onNodeWithContentDescription(FAVORITE).performClick()

    private fun favorites(): List<Favorite> = runBlocking { fixture.metadata.observeAllFavorites().first() }

    private fun setAlias(name: String, alias: String) = runBlocking { fixture.fileInfo.setAlias("print of $name", alias) }

    @Test
    fun favorite_marksTheImageAndASecondTapUnmarksIt() {
        show(images("a.png").single())
        awaitFavorite(on = false)

        toggleFavorite()
        awaitFavorite(on = true)
        assertEquals(listOf(Favorite("print of a.png", MediaKind.IMAGE)), favorites())

        toggleFavorite()
        awaitFavorite(on = false)
        assertEquals(emptyList<Favorite>(), favorites())
    }

    @Test
    fun favorite_afterPaging_belongsToTheImageNowOnScreen() {
        val (a, b) = images("a.png", "b.png")
        show(a, listOf(a, b))
        awaitFavorite(on = false)
        toggleFavorite()
        awaitFavorite(on = true)

        swipeToNext("a.png", to = "b.png")
        awaitFavorite(on = false)
        toggleFavorite()
        awaitFavorite(on = true)
        toggleFavorite()
        awaitFavorite(on = false)

        assertEquals(listOf(Favorite("print of a.png", MediaKind.IMAGE)), favorites())
        swipeToPrevious("b.png", to = "a.png")
        awaitFavorite(on = true)
    }

    @Test
    fun favorite_waitsUntilTheNextImageIsRead() {
        val (a, b) = images("a.png", "b.png")
        val reading = fixture.holdReading((b.source as FileOperationSource.Local).file.path)
        show(a, listOf(a, b))
        awaitFavorite(on = false)

        awaitPicture("a.png").performTouchInput { swipeLeft() }
        composeTestRule.waitUntilAtLeastOneExists(hasContentDescription(FAVORITE) and isNotEnabled(), 5_000)
        toggleFavorite()
        reading.complete(Unit)
        awaitTitle("b.png")
        awaitFavorite(on = false)
        assertEquals(emptyList<Favorite>(), favorites())

        toggleFavorite()
        awaitFavorite(on = true)
        assertEquals(listOf(Favorite("print of b.png", MediaKind.IMAGE)), favorites())
    }

    @Test
    fun aPhotoFromTheMediaStore_isMarkedByItsFileOnStorage() =
        assertSunsetIsMarked(OpenRequest.Image("content://${StoredPhotoProvider.AUTHORITY}/images/7"))

    @Test
    fun aPhotoHandedOverWithItsPlaceOnStorage_isMarkedByThatFile() =
        assertSunsetIsMarked(OpenRequest.File(FileOperationSource.Content("content://${StoredPhotoProvider.AUTHORITY}/images/7", "sunset.jpg")))

    private fun assertSunsetIsMarked(request: OpenRequest) {
        Robolectric.buildContentProvider(StoredPhotoProvider::class.java).create(StoredPhotoProvider.AUTHORITY)
        fixture.readable(StoredPhotoProvider.PATH, "print of sunset")
        show(request)
        awaitFavorite(on = false)

        toggleFavorite()
        awaitFavorite(on = true)
        composeTestRule.onNodeWithContentDescription(EDIT).performClick()

        assertEquals(listOf(Favorite("print of sunset", MediaKind.IMAGE)), favorites())
        composeTestRule.onNodeWithText("IMAGE sunset.jpg").assertExists()
    }

    @Test
    fun editInfo_opensTheEditorForTheImageOnScreen() {
        val (a, b) = images("a.png", "b.png")
        show(a, listOf(a, b))
        awaitFavorite(on = false)

        composeTestRule.onNodeWithContentDescription(EDIT).performClick()
        composeTestRule.onNodeWithText("IMAGE a.png").performClick()
        composeTestRule.onNodeWithText("IMAGE a.png").assertDoesNotExist()

        swipeToNext("a.png", to = "b.png")
        awaitFavorite(on = false)
        composeTestRule.onNodeWithContentDescription(EDIT).performClick()
        composeTestRule.onNodeWithText("IMAGE b.png").assertExists()
    }

    @Test
    fun editInfo_staysOpenWhenTheScreenIsRecreated() {
        fixture.navigator.open(images("a.png").single())
        val recreation = StateRestorationTester(composeTestRule)
        recreation.setContent { fixture.Viewer(editor = PathEditor) }
        awaitFavorite(on = false)
        composeTestRule.onNodeWithContentDescription(EDIT).performClick()

        recreation.emulateSavedInstanceStateRestore()

        awaitTitle("IMAGE a.png")
    }

    @Test
    fun editInfo_closesWhenAnotherImageIsOpened() {
        val (a, b) = images("a.png", "b.png")
        show(a)
        awaitFavorite(on = false)
        composeTestRule.onNodeWithContentDescription(EDIT).performClick()
        composeTestRule.onNodeWithText("IMAGE a.png").assertExists()

        composeTestRule.runOnUiThread { fixture.navigator.open(b) }
        awaitTitle("b.png")
        awaitFavorite(on = false)

        composeTestRule.onNodeWithText("IMAGE", substring = true).assertDoesNotExist()
    }

    @Test
    fun withoutAnEditor_onlyTheFavoriteIsOffered() {
        show(images("a.png").single(), editor = null)
        awaitFavorite(on = false)

        composeTestRule.onNodeWithContentDescription(EDIT).assertDoesNotExist()
    }

    @Test
    fun anImageInsideAnArchive_offersNeitherFavoriteNorEditing() {
        val archive = tempFolder.newFile("album.zip")
        ZipOutputStream(archive.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("inside.png"))
            zip.write((pngFile(tempFolder.root, "loose.png", 30, 20).source as FileOperationSource.Local).file.readBytes())
        }
        fixture.readable(archive.path, "print of the archive")
        show(OpenRequest.File(FileOperationSource.Archived(archive, "inside.png")))

        assertOffersNoFileInfo(title = "inside.png")
    }

    @Test
    fun anImageHandedOverWithoutAPlaceOnStorage_offersNeitherFavoriteNorEditing() {
        Robolectric.buildContentProvider(NamedImageProvider::class.java).create(NamedImageProvider.AUTHORITY)
        show(OpenRequest.File(FileOperationSource.Content("content://${NamedImageProvider.AUTHORITY}/images/5", "shared.png")))

        assertOffersNoFileInfo(title = "shared.png")
    }

    @Test
    fun anUnreadableFile_offersNeitherFavoriteNorEditing() {
        show(OpenRequest.File(FileOperationSource.Local(File(tempFolder.root, "gone.png"))))

        assertOffersNoFileInfo(title = "gone.png")
    }

    private fun assertOffersNoFileInfo(title: String) {
        awaitTitle(title)
        composeTestRule.onNodeWithContentDescription("회전").assertExists()
        composeTestRule.onNodeWithContentDescription(FAVORITE).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription(EDIT).assertDoesNotExist()
    }

    @Test
    fun title_showsTheAliasAndReturnsToTheFileNameWhenItIsCleared() {
        val request = images("a.png").single()
        setAlias("a.png", "제주 바다")
        show(request)

        awaitTitle("제주 바다")
        composeTestRule.onNodeWithText("a.png").assertDoesNotExist()

        setAlias("a.png", "")
        awaitTitle("a.png")
        composeTestRule.onNodeWithText("제주 바다").assertDoesNotExist()
    }

    @Test
    fun title_afterPaging_showsTheAliasOfTheImageNowOnScreen() {
        val (a, b) = images("a.png", "b.png")
        setAlias("b.png", "제주 바다")
        show(a, listOf(a, b))
        awaitTitle("a.png")

        swipeToNext("a.png", to = "제주 바다")

        composeTestRule.onNodeWithText("a.png").assertDoesNotExist()
    }

    private companion object {
        const val FAVORITE = "즐겨찾기"
        const val EDIT = "태그, 배우, 별칭 편집"
    }
}

class StoredPhotoProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor {
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATA)
        return MatrixCursor(columns).apply {
            addRow(columns.map { if (it == MediaStore.MediaColumns.DATA) PATH else PATH.substringAfterLast('/') })
        }
    }

    override fun getType(uri: Uri): String = "image/jpeg"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0

    companion object {
        const val AUTHORITY = "com.doggy.clip_manager.test.photos"
        const val PATH = "/storage/emulated/0/DCIM/sunset.jpg"
    }
}
