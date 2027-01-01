package com.doggy.clip_manager.feature.imageviewer

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import java.io.File
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

class OpensOnlyProvider : ContentProvider() {
    companion object {
        const val AUTHORITY = "com.example.opens.only"
        var refusal: RuntimeException? = null
        var refusesToOpen: RuntimeException? = null
        var opens = 0
        lateinit var photo: File

        fun serveAPhoto(width: Int) {
            photo = File.createTempFile("only", ".png")
            photo.outputStream().use { Bitmap.createBitmap(width, width / 2, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    override fun onCreate() = true
    override fun getType(uri: Uri) = "image/png"
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? {
        refusal?.let { throw it }
        return null
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        opens++
        refusesToOpen?.let { throw it }
        return ParcelFileDescriptor.open(photo, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<out String>?) = 0
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SharedPhotoRefusalTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val fixture = ImageViewerFixture()

    @Before
    fun register() {
        Robolectric.buildContentProvider(OpensOnlyProvider::class.java).create(OpensOnlyProvider.AUTHORITY)
        OpensOnlyProvider.serveAPhoto(width = 30)
    }

    private fun showsAPhotoWhoseAppAnswersAQueryWith(refusal: RuntimeException?) {
        OpensOnlyProvider.refusal = refusal
        OpensOnlyProvider.refusesToOpen = null
        fixture.navigator.open(OpenRequest.File(FileOperationSource.Content("content://${OpensOnlyProvider.AUTHORITY}/1", "shared.png")), emptyList())
        compose.setContent { fixture.Viewer() }
        compose.waitRunningMain(30_000) { compose.onAllNodes(hasContentDescription("shared.png")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun aSharedPhoto_whoseAppAnswersNoQuery_isShown() = showsAPhotoWhoseAppAnswersAQueryWith(null)

    @Test
    fun aSharedPhoto_whoseAppDoesNotSupportQueries_isShown() = showsAPhotoWhoseAppAnswersAQueryWith(UnsupportedOperationException("query is not supported"))

    @Test
    fun aSharedPhoto_whoseAppIsSignedOutForQueries_isShown() = showsAPhotoWhoseAppAnswersAQueryWith(IllegalStateException("signed out"))

    private fun zoomIn() {
        compose.onNode(hasContentDescription("shared.png")).performTouchInput {
            pinch(center.copy(x = centerX - 8), center.copy(x = centerX - 140), center.copy(x = centerX + 8), center.copy(x = centerX + 140))
        }
        compose.waitForIdle()
    }

    private fun zoomingAPhotoWhoseAppThen(refusal: RuntimeException?) {
        OpensOnlyProvider.serveAPhoto(width = 6000)
        showsAPhotoWhoseAppAnswersAQueryWith(null)
        compose.waitForIdle()
        val before = OpensOnlyProvider.opens
        OpensOnlyProvider.refusesToOpen = refusal
        repeat(3) { zoomIn() }
        compose.waitRunningMain(30_000) { OpensOnlyProvider.opens > before }
        zoomIn()
        compose.onNode(hasContentDescription("shared.png")).assertExists()
    }

    @Test
    fun zooming_whenTheAppServesThePhoto_keepsTheViewer() = zoomingAPhotoWhoseAppThen(null)

    @Test
    fun zooming_whenTheAppNoLongerServesThePhoto_keepsTheViewer() = zoomingAPhotoWhoseAppThen(IllegalStateException("signed out"))

    @Test
    fun zooming_whenThePermissionIsGone_keepsTheViewer() = zoomingAPhotoWhoseAppThen(SecurityException("no grant"))
}
