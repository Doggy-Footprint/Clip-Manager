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
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenState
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

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ImageViewerTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val navigator = RecordingNavigator()

    private fun open(request: OpenRequest) {
        val viewer = ImageViewer(SourceReader(context, ArchiveRepository()))
        composeTestRule.setContent {
            CompositionLocalProvider(LocalExtensionNavigator provides navigator) {
                viewer.Content(request, Modifier)
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun openImageRequest() = open(OpenRequest.Image("content://media/external/images/media/1"))

    @Test
    fun imageRequest_showsCloseControlThatClosesTheOverlay() {
        openImageRequest()
        composeTestRule.waitUntilAtLeastOneExists(hasContentDescription("뒤로"), 5_000)

        composeTestRule.onNode(hasContentDescription("뒤로")).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, navigator.closed)
    }

    @Test
    fun imageRequest_systemBackClosesTheOverlay() {
        openImageRequest()

        composeTestRule.runOnUiThread { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()

        assertEquals(1, navigator.closed)
    }

    @Test
    fun imageRequest_closeBarShowsTheDisplayName() {
        Robolectric.buildContentProvider(NamedImageProvider::class.java).create(NamedImageProvider.AUTHORITY)

        open(OpenRequest.Image("content://${NamedImageProvider.AUTHORITY}/images/7"))

        composeTestRule.waitUntilAtLeastOneExists(hasText("sunset.jpg"), 5_000)
    }

    @Test
    fun fileRequest_closeBarShowsTheFileName() {
        val png = File(tempFolder.root, "photo.png").also { it.writeBytes(ByteArray(0)) }

        open(OpenRequest.File(FileOperationSource.Local(png)))

        composeTestRule.waitUntilAtLeastOneExists(hasText("photo.png"), 5_000)
    }
}

private class RecordingNavigator : ExtensionNavigator {
    var closed = 0

    override val openState = OpenState()
    override val isFullscreen = false

    override fun open(request: OpenRequest) = Unit

    override fun closeOverlay() {
        closed++
    }

    override fun setFullscreen(fullscreen: Boolean) = Unit

    override fun openSettings(sectionId: String?) = Unit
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
