package com.doggy.clip_manager.feature.imageviewer

import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import kotlin.math.roundToInt

internal fun Modifier.animatedDrawable(drawable: Drawable, orientation: Orientation): Modifier = this then AnimatedDrawableElement(drawable, orientation)

private data class AnimatedDrawableElement(val drawable: Drawable, val orientation: Orientation) : ModifierNodeElement<AnimatedDrawableNode>() {
    override fun create() = AnimatedDrawableNode(drawable, orientation)

    override fun update(node: AnimatedDrawableNode) = node.show(drawable, orientation)
}

private class AnimatedDrawableNode(private var drawable: Drawable, private var orientation: Orientation) : Modifier.Node(), DrawModifierNode, Drawable.Callback {
    private val main = Handler(Looper.getMainLooper())

    fun show(next: Drawable, nextOrientation: Orientation) {
        if (nextOrientation != orientation) {
            orientation = nextOrientation
            invalidateDraw()
        }
        if (next === drawable) return
        stop()
        drawable = next
        if (isAttached) start()
    }

    override fun onAttach() = start()

    override fun onDetach() = stop()

    private fun start() {
        drawable.callback = this
        (drawable as? Animatable)?.start()
    }

    private fun stop() {
        (drawable as? Animatable)?.stop()
        drawable.callback = null
    }

    override fun ContentDrawScope.draw() {
        val intrinsic = Size(drawable.intrinsicWidth.toFloat(), drawable.intrinsicHeight.toFloat())
        drawOriented(orientation, fitted(orientation.displayed(intrinsic))) { stored ->
            drawable.setBounds(0, 0, stored.width.roundToInt(), stored.height.roundToInt())
            drawIntoCanvas { drawable.draw(it.nativeCanvas) }
        }
        drawContent()
    }

    override fun invalidateDrawable(who: Drawable) = invalidateDraw()

    override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
        main.postAtTime(what, `when`)
    }

    override fun unscheduleDrawable(who: Drawable, what: Runnable) = main.removeCallbacks(what)
}
