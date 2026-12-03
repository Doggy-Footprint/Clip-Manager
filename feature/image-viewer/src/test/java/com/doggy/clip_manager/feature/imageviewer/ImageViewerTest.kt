package com.doggy.clip_manager.feature.imageviewer

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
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
class ImageViewerTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val navigator = QueueNavigator()

    private fun show(request: OpenRequest, queue: List<OpenRequest> = emptyList()) {
        navigator.open(request, queue)
        val viewer = ImageViewer(SourceReader(context, ArchiveRepository()))
        composeTestRule.setContent {
            CompositionLocalProvider(LocalExtensionNavigator provides navigator) {
                viewer.Content(navigator.openState.overlay, Modifier)
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun showShown(request: OpenRequest.File, queue: List<OpenRequest> = emptyList()) {
        show(request, queue)
        composeTestRule.waitUntilAtLeastOneExists(hasContentDescription(request.source.name), 5_000)
    }

    private fun queueOpenedAt(index: Int): List<OpenRequest.File> {
        val queue = listOf("a.png", "b.png", "c.png").map { pngFile(tempFolder.root, it, 300, 200) }
        showShown(queue[index], queue)
        return queue
    }

    private fun swipe(name: String, left: Boolean) {
        composeTestRule.onNodeWithContentDescription(name).performTouchInput { if (left) swipeLeft() else swipeRight() }
        composeTestRule.waitForIdle()
    }

    @Test
    fun imageRequest_showsCloseControlThatClosesTheOverlay() {
        show(OpenRequest.Image("content://media/external/images/media/1"))
        composeTestRule.waitUntilAtLeastOneExists(hasContentDescription("뒤로"), 5_000)

        composeTestRule.onNode(hasContentDescription("뒤로")).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, navigator.closed)
    }

    @Test
    fun imageRequest_systemBackClosesTheOverlay() {
        show(OpenRequest.Image("content://media/external/images/media/1"))

        composeTestRule.runOnUiThread { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()

        assertEquals(1, navigator.closed)
    }

    @Test
    fun imageRequest_closeBarShowsTheDisplayName() {
        Robolectric.buildContentProvider(NamedImageProvider::class.java).create(NamedImageProvider.AUTHORITY)

        show(OpenRequest.Image("content://${NamedImageProvider.AUTHORITY}/images/7"))

        composeTestRule.waitUntilAtLeastOneExists(hasText("sunset.jpg"), 5_000)
    }

    @Test
    fun fileRequest_closeBarShowsTheFileName() {
        val png = File(tempFolder.root, "photo.png").also { it.writeBytes(ByteArray(0)) }

        show(OpenRequest.File(FileOperationSource.Local(png)))

        composeTestRule.waitUntilAtLeastOneExists(hasText("photo.png"), 5_000)
    }

    @Test
    fun swipeLeft_opensTheNextImageInTheQueue() {
        queueOpenedAt(1)

        swipe("b.png", left = true)

        assertEquals(listOf(1), navigator.adjacentOffsets)
        composeTestRule.waitUntilAtLeastOneExists(hasText("c.png"), 5_000)
    }

    @Test
    fun swipeRight_opensThePreviousImageInTheQueue() {
        queueOpenedAt(1)

        swipe("b.png", left = false)

        assertEquals(listOf(-1), navigator.adjacentOffsets)
        composeTestRule.waitUntilAtLeastOneExists(hasText("a.png"), 5_000)
    }

    @Test
    fun swipeRight_onTheFirstImage_opensNothing() {
        queueOpenedAt(0)

        swipe("a.png", left = false)

        assertEquals(emptyList<Int>(), navigator.adjacentOffsets)
        composeTestRule.onNode(hasText("a.png")).assertExists()
    }

    @Test
    fun swipeLeft_onTheLastImage_opensNothing() {
        queueOpenedAt(2)

        swipe("c.png", left = true)

        assertEquals(emptyList<Int>(), navigator.adjacentOffsets)
        composeTestRule.onNode(hasText("c.png")).assertExists()
    }

    @Test
    fun swipe_withoutAQueue_opensNothing() {
        showShown(pngFile(tempFolder.root, "solo.png", 300, 200))

        swipe("solo.png", left = true)
        swipe("solo.png", left = false)

        assertEquals(emptyList<Int>(), navigator.adjacentOffsets)
    }

    @Test
    fun swipe_whileZoomed_pansToTheEdgeBeforeOpeningTheNext() {
        queueOpenedAt(1)
        composeTestRule.onNodeWithContentDescription("b.png").performTouchInput { doubleClick(center) }
        composeTestRule.waitForIdle()

        swipe("b.png", left = true)
        assertEquals(emptyList<Int>(), navigator.adjacentOffsets)

        swipe("b.png", left = true)
        assertEquals(listOf(1), navigator.adjacentOffsets)
    }

    @Test
    fun aZoomedPhoto_isShownWholeAgain_afterPagingAwayAndBack() {
        queueOpenedAt(1)
        val whole = composeTestRule.onNodeWithContentDescription("b.png").fetchSemanticsNode().positionInRoot
        composeTestRule.onNodeWithContentDescription("b.png").performTouchInput { doubleClick(center) }
        composeTestRule.waitForIdle()
        swipe("b.png", left = true)
        swipe("b.png", left = true)
        composeTestRule.waitUntilAtLeastOneExists(hasText("c.png"), 5_000)

        swipe("c.png", left = false)
        composeTestRule.waitUntilAtLeastOneExists(hasText("b.png"), 5_000)

        val shown = composeTestRule.onNodeWithContentDescription("b.png").fetchSemanticsNode().positionInRoot
        assertEquals(whole.x, shown.x, 0.5f)
        assertEquals(whole.y, shown.y, 0.5f)
    }
}

class NamedImageProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor =
        MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply { addRow(arrayOf("sunset.jpg")) }

    override fun getType(uri: Uri): String = "image/jpeg"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0

    companion object {
        const val AUTHORITY = "com.doggy.clip_manager.test.images"
    }
}
