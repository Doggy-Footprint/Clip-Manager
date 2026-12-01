package com.doggy.clip_manager.feature.imageviewer

import android.media.ExifInterface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import kotlin.math.max
import kotlin.math.min

internal enum class Orientation(val quarterTurns: Int, val mirrored: Boolean) {
    NORMAL(0, mirrored = false),
    MIRRORED(0, mirrored = true),
    ROTATED_90(1, mirrored = false),
    ROTATED_90_MIRRORED(1, mirrored = true),
    ROTATED_180(2, mirrored = false),
    ROTATED_180_MIRRORED(2, mirrored = true),
    ROTATED_270(3, mirrored = false),
    ROTATED_270_MIRRORED(3, mirrored = true),
    ;

    val degrees: Int get() = quarterTurns * 90

    private val swapsAxes: Boolean get() = quarterTurns % 2 == 1

    fun displayed(stored: Size): Size = if (swapsAxes) Size(stored.height, stored.width) else stored

    fun displayed(stored: IntSize): IntSize = if (swapsAxes) IntSize(stored.height, stored.width) else stored

    fun stored(displayed: Size): Size = displayed(displayed)

    fun turnedClockwise(turns: Int): Orientation = of(Math.floorMod(quarterTurns + if (mirrored) -turns else turns, 4), mirrored)

    fun toDisplayed(stored: Rect): Rect = mapCorners(stored, ::displayedPoint)

    fun toStored(displayed: Rect): Rect = mapCorners(displayed, ::storedPoint)

    private fun displayedPoint(stored: Offset): Offset {
        var point = stored
        repeat(quarterTurns) { point = Offset(1f - point.y, point.x) }
        return if (mirrored) Offset(1f - point.x, point.y) else point
    }

    private fun storedPoint(displayed: Offset): Offset {
        var point = if (mirrored) Offset(1f - displayed.x, displayed.y) else displayed
        repeat(quarterTurns) { point = Offset(point.y, 1f - point.x) }
        return point
    }

    companion object {
        fun of(quarterTurns: Int, mirrored: Boolean): Orientation = entries.first { it.quarterTurns == quarterTurns && it.mirrored == mirrored }

        fun fromExif(tag: Int): Orientation? = EXIF[tag]

        private val EXIF = mapOf(
            ExifInterface.ORIENTATION_NORMAL to NORMAL,
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL to MIRRORED,
            ExifInterface.ORIENTATION_ROTATE_180 to ROTATED_180,
            ExifInterface.ORIENTATION_FLIP_VERTICAL to ROTATED_180_MIRRORED,
            ExifInterface.ORIENTATION_TRANSPOSE to ROTATED_90_MIRRORED,
            ExifInterface.ORIENTATION_ROTATE_90 to ROTATED_90,
            ExifInterface.ORIENTATION_TRANSVERSE to ROTATED_270_MIRRORED,
            ExifInterface.ORIENTATION_ROTATE_270 to ROTATED_270,
        )
    }
}

private fun mapCorners(rect: Rect, map: (Offset) -> Offset): Rect {
    val a = map(rect.topLeft)
    val b = map(rect.bottomRight)
    return Rect(min(a.x, b.x), min(a.y, b.y), max(a.x, b.x), max(a.y, b.y))
}
