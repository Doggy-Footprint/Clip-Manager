package com.doggy.clip_manager.feature.audioplayer

import android.graphics.Bitmap
import androidx.media3.common.MediaMetadata
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class AudioTagsTest {
    @Test
    fun audioTags_trimsTagsAndDropsBlankOnes() {
        val metadata = MediaMetadata.Builder()
            .setTitle("  Orange Tone ")
            .setArtist(" ")
            .setAlbumTitle("Fixtures")
            .setDisplayTitle("01_orange_tone.mp3")
            .build()

        assertEquals(AudioTags(title = "Orange Tone", album = "Fixtures"), audioTags(metadata))
    }

    @Test
    fun audioTags_untaggedFileHasNoTags() {
        assertEquals(AudioTags(), audioTags(MediaMetadata.Builder().setDisplayTitle("tone.wav").build()))
    }

    @Test
    fun decodeImage_shrinksALargePictureTowardTheTarget() {
        val png = ByteArrayOutputStream().also {
            Bitmap.createBitmap(3000, 1500, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
        }.toByteArray()

        val artwork = decodeImage(png)

        assertEquals(1500 to 750, artwork?.width to artwork?.height)
    }

    @Test
    fun imageSampleSize_keepsTheLongSideAtLeastTheTarget() {
        assertEquals(1, imageSampleSize(600, 600, maxPx = 1024))
        assertEquals(1, imageSampleSize(2047, 1000, maxPx = 1024))
        assertEquals(2, imageSampleSize(2048, 1000, maxPx = 1024))
        assertEquals(2, imageSampleSize(3000, 3000, maxPx = 1024))
        assertEquals(4, imageSampleSize(1000, 4096, maxPx = 1024))
        assertEquals(1, imageSampleSize(-1, -1, maxPx = 1024))
    }
}
