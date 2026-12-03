package com.doggy.clip_manager.feature.imageviewer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.media.ExifInterface
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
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
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImageOrientationTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val navigator = QueueNavigator()

    private fun show(request: OpenRequest.File, queue: List<OpenRequest> = emptyList()) {
        navigator.open(request, queue)
        val viewer = ImageViewer(SourceReader(context, ArchiveRepository()))
        composeTestRule.setContent {
            CompositionLocalProvider(LocalExtensionNavigator provides navigator) {
                viewer.Content(navigator.openState.overlay, Modifier)
            }
        }
        composeTestRule.waitUntilAtLeastOneExists(hasContentDescription(request.source.name), 5_000)
    }

    @Test
    fun exifRotate90_showsThePhotoUpright() {
        show(quadrantJpeg("rotate90.jpg", ExifInterface.ORIENTATION_ROTATE_90))

        assertEquals(Seen(portrait = true, Swatch.GREEN, Swatch.RED, Swatch.YELLOW, Swatch.BLUE), seen("rotate90.jpg"))
    }

    @Test
    fun exifRotate180_showsThePhotoUpright() {
        show(quadrantJpeg("rotate180.jpg", ExifInterface.ORIENTATION_ROTATE_180))

        assertEquals(Seen(portrait = false, Swatch.YELLOW, Swatch.GREEN, Swatch.BLUE, Swatch.RED), seen("rotate180.jpg"))
    }

    @Test
    fun exifFlipHorizontal_showsThePhotoMirrored() {
        show(quadrantJpeg("mirror.jpg", ExifInterface.ORIENTATION_FLIP_HORIZONTAL))

        assertEquals(Seen(portrait = false, Swatch.BLUE, Swatch.RED, Swatch.YELLOW, Swatch.GREEN), seen("mirror.jpg"))
    }

    @Test
    fun exifTranspose_showsThePhotoFlippedOverItsDiagonal() {
        show(quadrantJpeg("transpose.jpg", ExifInterface.ORIENTATION_TRANSPOSE))

        assertEquals(Seen(portrait = true, Swatch.RED, Swatch.GREEN, Swatch.BLUE, Swatch.YELLOW), seen("transpose.jpg"))
    }

    @Test
    fun exifNormal_showsThePhotoAsStored() {
        show(quadrantJpeg("normal.jpg", ExifInterface.ORIENTATION_NORMAL))

        assertEquals(Seen(portrait = false, Swatch.RED, Swatch.BLUE, Swatch.GREEN, Swatch.YELLOW), seen("normal.jpg"))
    }

    @Test
    fun rotate_turnsAnExifRotatedPhotoAQuarterClockwise() {
        show(quadrantJpeg("rotate90.jpg", ExifInterface.ORIENTATION_ROTATE_90))

        rotate()

        assertEquals(Seen(portrait = false, Swatch.YELLOW, Swatch.GREEN, Swatch.BLUE, Swatch.RED), seen("rotate90.jpg"))
    }

    @Test
    fun rotate_turnsAnExifMirroredPhotoAQuarterClockwise() {
        show(quadrantJpeg("mirror.jpg", ExifInterface.ORIENTATION_FLIP_HORIZONTAL))

        rotate()

        assertEquals(Seen(portrait = true, Swatch.YELLOW, Swatch.BLUE, Swatch.GREEN, Swatch.RED), seen("mirror.jpg"))
    }

    @Test
    fun rotate_fourTimes_returnsToTheExifUprightView() {
        show(quadrantJpeg("rotate90.jpg", ExifInterface.ORIENTATION_ROTATE_90))

        repeat(4) { rotate() }

        assertEquals(Seen(portrait = true, Swatch.GREEN, Swatch.RED, Swatch.YELLOW, Swatch.BLUE), seen("rotate90.jpg"))
    }

    @Test
    fun rotate_isForgottenWhenPagingToAnotherImage() {
        val queue = listOf(quadrantJpeg("a.jpg", ExifInterface.ORIENTATION_NORMAL), quadrantJpeg("b.jpg", ExifInterface.ORIENTATION_NORMAL))
        show(queue[0], queue)
        val upright = Seen(portrait = false, Swatch.RED, Swatch.BLUE, Swatch.GREEN, Swatch.YELLOW)

        rotate()
        composeTestRule.onNodeWithContentDescription("a.jpg").performTouchInput { swipeLeft() }
        composeTestRule.waitUntilAtLeastOneExists(hasText("b.jpg"), 5_000)
        assertEquals(upright, seen("b.jpg"))

        composeTestRule.onNodeWithContentDescription("b.jpg").performTouchInput { swipeRight() }
        composeTestRule.waitUntilAtLeastOneExists(hasText("a.jpg"), 5_000)
        assertEquals(upright, seen("a.jpg"))
    }

    private fun rotate() {
        composeTestRule.onNodeWithContentDescription("회전").performClick()
        composeTestRule.waitForIdle()
    }

    private fun quadrantJpeg(name: String, orientation: Int): OpenRequest.File {
        val file = File(tempFolder.root, name)
        val bitmap = Bitmap.createBitmap(STORED_WIDTH, STORED_HEIGHT, Bitmap.Config.ARGB_8888)
        val midX = STORED_WIDTH / 2f
        val midY = STORED_HEIGHT / 2f
        Canvas(bitmap).apply {
            drawRect(0f, 0f, midX, midY, Swatch.RED.paint())
            drawRect(midX, 0f, STORED_WIDTH.toFloat(), midY, Swatch.BLUE.paint())
            drawRect(0f, midY, midX, STORED_HEIGHT.toFloat(), Swatch.GREEN.paint())
            drawRect(midX, midY, STORED_WIDTH.toFloat(), STORED_HEIGHT.toFloat(), Swatch.YELLOW.paint())
        }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            saveAttributes()
        }
        return OpenRequest.File(FileOperationSource.Local(file))
    }

    private fun seen(name: String): Seen {
        composeTestRule.waitForIdle()
        val bounds = composeTestRule.onNodeWithContentDescription(name).fetchSemanticsNode().boundsInWindow
        val root = composeTestRule.activity.window.decorView
        val window = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        val pixels = Bitmap.createBitmap(window, bounds.left.toInt(), bounds.top.toInt(), bounds.width.toInt(), bounds.height.toInt())
        val painted = (0 until pixels.height).flatMap { y -> (0 until pixels.width).map { x -> x to y } }
            .filter { (x, y) -> Swatch.of(pixels.getPixel(x, y)) != null }
        val left = painted.minOf { it.first }
        val right = painted.maxOf { it.first }
        val top = painted.minOf { it.second }
        val bottom = painted.maxOf { it.second }
        fun at(fx: Float, fy: Float): Swatch? {
            return Swatch.of(pixels.getPixel((left + (right - left) * fx).toInt(), (top + (bottom - top) * fy).toInt()))
        }
        return Seen(bottom - top > right - left, at(0.25f, 0.25f), at(0.75f, 0.25f), at(0.25f, 0.75f), at(0.75f, 0.75f))
    }

    internal data class Seen(val portrait: Boolean, val topLeft: Swatch?, val topRight: Swatch?, val bottomLeft: Swatch?, val bottomRight: Swatch?)

    internal enum class Swatch(val r: Int, val g: Int, val b: Int) {
        RED(230, 20, 20),
        BLUE(20, 20, 230),
        GREEN(20, 200, 20),
        YELLOW(230, 220, 20),
        ;

        fun paint() = Paint().apply { color = android.graphics.Color.rgb(r, g, b) }

        companion object {
            fun of(pixel: Int): Swatch? = entries.firstOrNull {
                val dr = android.graphics.Color.red(pixel) - it.r
                val dg = android.graphics.Color.green(pixel) - it.g
                val db = android.graphics.Color.blue(pixel) - it.b
                dr * dr + dg * dg + db * db < 60 * 60
            }
        }
    }

    private companion object {
        const val STORED_WIDTH = 200
        const val STORED_HEIGHT = 100
    }
}
