package com.doggy.clip_manager.feature.videoplayer

import android.content.Context
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.core.content.edit
import kotlin.math.roundToInt

internal enum class AspectMode { FIT, FILL, STRETCH, RATIO_16_9, RATIO_4_3 }

internal fun aspectFrame(mode: AspectMode, videoAspect: Float?, surfaceWidth: Int, surfaceHeight: Int): IntRect {
    val surface = IntRect(0, 0, surfaceWidth, surfaceHeight)
    if (surfaceWidth <= 0 || surfaceHeight <= 0) return surface
    val ratio = when (mode) {
        AspectMode.FIT, AspectMode.FILL -> videoAspect?.takeIf { it > 0f }
        AspectMode.STRETCH -> null
        AspectMode.RATIO_16_9 -> 16f / 9f
        AspectMode.RATIO_4_3 -> 4f / 3f
    } ?: return surface
    val surfaceIsWider = surfaceWidth.toFloat() / surfaceHeight > ratio
    val matchHeight = if (mode == AspectMode.FILL) !surfaceIsWider else surfaceIsWider
    val size = if (matchHeight) {
        IntSize((surfaceHeight * ratio).roundToInt(), surfaceHeight)
    } else {
        IntSize(surfaceWidth, (surfaceWidth / ratio).roundToInt())
    }
    val offset = IntOffset(((surfaceWidth - size.width) / 2f).roundToInt(), ((surfaceHeight - size.height) / 2f).roundToInt())
    return IntRect(offset, size)
}

internal fun Modifier.videoFrame(mode: AspectMode, videoAspect: Float?): Modifier = layout { measurable, constraints ->
    val frame = aspectFrame(mode, videoAspect, constraints.maxWidth, constraints.maxHeight)
    val placeable = measurable.measure(Constraints.fixed(frame.width, frame.height))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(frame.left, frame.top) }
}

internal class AspectModePreference(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var mode: AspectMode
        get() = prefs.getString(KEY, null).let { stored -> AspectMode.entries.firstOrNull { it.name == stored } } ?: AspectMode.FIT
        set(value) {
            prefs.edit { putString(KEY, value.name) }
        }

    private companion object {
        const val PREFS = "feature_video_player"
        const val KEY = "aspect_mode"
    }
}
