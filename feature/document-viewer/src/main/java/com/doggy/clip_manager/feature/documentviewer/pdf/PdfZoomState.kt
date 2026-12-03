package com.doggy.clip_manager.feature.documentviewer.pdf

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.AnimationVector
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val DOUBLE_TAP_MILLIS = 250

@Stable
internal class PdfZoomState(private val list: LazyListState, private val scope: CoroutineScope) {
    var zoom by mutableStateOf(Zoom())
        private set
    var viewport by mutableStateOf(Size.Zero)
        private set
    private var motion: Job? = null

    fun onViewportChanged(size: Size) {
        viewport = size
        zoom = zoom.clampedTo(size)
    }

    fun zoomBy(factor: Float, focus: Offset) {
        zoom = zoom.zoomedAt(focus, factor, viewport)
    }

    fun panBy(delta: Offset): Offset {
        val before = zoom
        val scrolled = list.dispatchRawDelta(-delta.y / before.scale) * before.scale
        val after = before.translatedBy(Offset(delta.x, delta.y + scrolled), viewport)
        zoom = after
        return after.offset - before.offset - Offset(0f, scrolled)
    }

    fun stop() {
        motion?.cancel()
    }

    fun fling(velocity: Velocity, decay: DecayAnimationSpec<Offset>) {
        stop()
        motion = scope.launch {
            var previous = Offset.Zero
            AnimationState(Offset.VectorConverter, Offset.Zero, AnimationVector(velocity.x, velocity.y)).animateDecay(decay) {
                val delta = value - previous
                previous = value
                if (delta != Offset.Zero && panBy(delta) == Offset.Zero) cancelAnimation()
            }
        }
    }

    fun toggleZoom(focus: Offset) {
        stop()
        val target = if (zoom.isZoomed) MIN_ZOOM else DOUBLE_TAP_ZOOM
        motion = scope.launch {
            animate(zoom.scale, target, animationSpec = tween(DOUBLE_TAP_MILLIS)) { scale, _ -> zoomBy(scale / zoom.scale, focus) }
        }
    }

    suspend fun jumpTo(page: Int) {
        stop()
        list.scrollToItem(page)
        zoom = zoom.copy(offset = zoom.offset.copy(y = 0f))
    }
}
