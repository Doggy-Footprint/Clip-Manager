package com.doggy.clip_manager.feature.imageviewer

import android.media.ExifInterface
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OrientationTest {

    private val topLeftStrip = Rect(0f, 0f, 0.5f, 0.25f)

    private data class Row(val exif: Int, val orientation: Orientation, val storedOfTopLeftStrip: Rect, val portraitOfLandscape: Boolean)

    private val table = listOf(
        Row(ExifInterface.ORIENTATION_NORMAL, Orientation.NORMAL, Rect(0f, 0f, 0.5f, 0.25f), portraitOfLandscape = false),
        Row(ExifInterface.ORIENTATION_FLIP_HORIZONTAL, Orientation.MIRRORED, Rect(0.5f, 0f, 1f, 0.25f), portraitOfLandscape = false),
        Row(ExifInterface.ORIENTATION_ROTATE_180, Orientation.ROTATED_180, Rect(0.5f, 0.75f, 1f, 1f), portraitOfLandscape = false),
        Row(ExifInterface.ORIENTATION_FLIP_VERTICAL, Orientation.ROTATED_180_MIRRORED, Rect(0f, 0.75f, 0.5f, 1f), portraitOfLandscape = false),
        Row(ExifInterface.ORIENTATION_TRANSPOSE, Orientation.ROTATED_90_MIRRORED, Rect(0f, 0f, 0.25f, 0.5f), portraitOfLandscape = true),
        Row(ExifInterface.ORIENTATION_ROTATE_90, Orientation.ROTATED_90, Rect(0f, 0.5f, 0.25f, 1f), portraitOfLandscape = true),
        Row(ExifInterface.ORIENTATION_TRANSVERSE, Orientation.ROTATED_270_MIRRORED, Rect(0.75f, 0.5f, 1f, 1f), portraitOfLandscape = true),
        Row(ExifInterface.ORIENTATION_ROTATE_270, Orientation.ROTATED_270, Rect(0.75f, 0f, 1f, 0.5f), portraitOfLandscape = true),
    )

    @Test
    fun everyExifValue_mapsTheDisplayedTopLeftStripToTheStoredPixelsItShows() {
        for (row in table) {
            val orientation = Orientation.fromExif(row.exif)
            assertEquals("exif ${row.exif}", row.orientation, orientation)
            assertEquals("exif ${row.exif}", row.storedOfTopLeftStrip, row.orientation.toStored(topLeftStrip))
            assertEquals("exif ${row.exif}", topLeftStrip, row.orientation.toDisplayed(row.storedOfTopLeftStrip))
            val shown = row.orientation.displayed(Size(4000f, 3000f))
            assertEquals("exif ${row.exif}", row.portraitOfLandscape, shown.height > shown.width)
            assertEquals("exif ${row.exif}", Size(4000f, 3000f), row.orientation.stored(shown))
        }
    }

    @Test
    fun turningClockwise_composesAfterTheExifTransform() {
        assertEquals(Orientation.ROTATED_180, Orientation.ROTATED_90.turnedClockwise(1))
        assertEquals(Orientation.ROTATED_270_MIRRORED, Orientation.MIRRORED.turnedClockwise(1))
        assertEquals(Orientation.NORMAL, Orientation.ROTATED_270.turnedClockwise(1))
        val stored = Rect(0f, 0f, 0.5f, 0.25f)
        for (orientation in Orientation.entries) {
            val shown = orientation.toDisplayed(stored)
            val shownAfterAQuarterClockwise = Rect(1f - shown.bottom, shown.left, 1f - shown.top, shown.right)
            assertEquals("$orientation", shownAfterAQuarterClockwise, orientation.turnedClockwise(1).toDisplayed(stored))
            assertEquals("$orientation", orientation, orientation.turnedClockwise(4))
        }
    }

    @Test
    fun undefinedOrUnknownExif_hasNoOrientation() {
        assertNull(Orientation.fromExif(ExifInterface.ORIENTATION_UNDEFINED))
        assertNull(Orientation.fromExif(9))
    }
}
