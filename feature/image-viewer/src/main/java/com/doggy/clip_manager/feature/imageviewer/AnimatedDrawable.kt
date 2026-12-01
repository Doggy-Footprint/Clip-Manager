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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import kotlin.math.roundToInt

internal fun Modifier.animatedDrawable(drawable: Drawable): Modifier = this then AnimatedDrawableElement(drawable)

private data class AnimatedDrawableElement(val drawable: Drawable) : ModifierNodeElement<AnimatedDrawableNode>() {
    override fun create() = AnimatedDrawableNode(drawable)

    override fun update(node: AnimatedDrawableNode) = node.show(drawable)
}

private class AnimatedDrawableNode(private var drawable: Drawable) : Modifier.Node(), DrawModifierNode, Drawable.Callback {
    private val main = Handler(Looper.getMainLooper())

    fun show(next: Drawable) {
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
        val fit = ContentScale.Fit.computeScaleFactor(intrinsic, size)
        val width = intrinsic.width * fit.scaleX
        val height = intrinsic.height * fit.scaleY
        val left = (size.width - width) / 2f
        val top = (size.height - height) / 2f
        drawable.setBounds(left.roundToInt(), top.roundToInt(), (left + width).roundToInt(), (top + height).roundToInt())
        drawIntoCanvas { drawable.draw(it.nativeCanvas) }
        drawContent()
    }

    override fun invalidateDrawable(who: Drawable) = invalidateDraw()

    override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
        main.postAtTime(what, `when`)
    }

    override fun unscheduleDrawable(who: Drawable, what: Runnable) = main.removeCallbacks(what)
}
