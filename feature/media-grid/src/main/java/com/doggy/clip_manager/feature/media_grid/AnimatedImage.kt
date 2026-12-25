package com.doggy.clip_manager.feature.media_grid

import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlin.math.roundToInt

@Composable
internal fun AnimatedImage(drawable: Drawable, description: String, modifier: Modifier = Modifier) {
    val painter = remember(drawable) { AnimatedPainter(drawable) }
    LifecycleStartEffect(painter) {
        painter.start()
        onStopOrDispose { painter.stop() }
    }
    Image(painter = painter, contentDescription = description, contentScale = ContentScale.Crop, modifier = modifier)
}

private class AnimatedPainter(private val drawable: Drawable) : Painter(), Drawable.Callback {
    private val main = Handler(Looper.getMainLooper())
    private var frame by mutableStateOf(drawable, neverEqualPolicy())

    override val intrinsicSize = Size(drawable.intrinsicWidth.toFloat(), drawable.intrinsicHeight.toFloat())

    fun start() {
        drawable.callback = this
        (drawable as? Animatable)?.start()
    }

    fun stop() {
        (drawable as? Animatable)?.stop()
        drawable.callback = null
    }

    override fun DrawScope.onDraw() {
        val shown = frame
        shown.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt())
        drawIntoCanvas { shown.draw(it.nativeCanvas) }
    }

    override fun invalidateDrawable(who: Drawable) {
        frame = who
    }

    override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
        main.postAtTime(what, `when`)
    }

    override fun unscheduleDrawable(who: Drawable, what: Runnable) = main.removeCallbacks(what)
}
