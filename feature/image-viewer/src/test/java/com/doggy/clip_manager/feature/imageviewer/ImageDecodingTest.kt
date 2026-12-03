package com.doggy.clip_manager.feature.imageviewer

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImageDecodingTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun decode(file: File): DecodedImage = decodeImage(context.contentResolver, Uri.fromFile(file).toString())

    @Test
    fun png_decodesAsAStillImageWithItsFullResolution() {
        val png = pngFile(tempFolder.root, "still.png", 300, 200).source.name

        val image = decode(File(tempFolder.root, png))

        assertTrue("$image", image is StillImage)
        assertEquals(ImageBounds(300, 200, "image/png"), image.bounds)
    }

    @Test
    fun largeImage_isDecodedWithinTheFitBudget() {
        val png = pngFile(tempFolder.root, "wide.png", 5000, 100).source.name

        val image = decode(File(tempFolder.root, png)) as StillImage

        assertEquals(5000, image.bounds.width)
        assertTrue("decoded ${image.bitmap.width}px wide", image.bitmap.width <= 2048)
    }
}
