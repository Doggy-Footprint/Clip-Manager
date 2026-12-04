package com.doggy.clip_manager.core.ui

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.fastAll
import androidx.compose.ui.util.fastAny
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Stable
class ZoomState(
    val contentSize: Size,
    val doubleTapScale: Float = DEFAULT_DOUBLE_TAP_SCALE,
) {
    var transform: ZoomTransform by mutableStateOf(ZoomTransform.Identity)
        private set

    private var viewport: Size by mutableStateOf(Size.Zero)

    private val frame: ZoomFrame get() = ZoomFrame(viewport, contentSize)

    val maxScale: Float get() = frame.maxScale

    private val mutex = MutatorMutex()

    val isZoomed: Boolean get() = transform.scale > 1f

    val visibleContent: Rect get() = frame.visibleContent(transform)

    suspend fun reset() = mutex.mutate { transform = ZoomTransform.Identity }

    internal fun resize(size: Size) {
        viewport = size
        transform = frame.clamp(transform)
    }

    internal fun consumesDrag(drag: Offset): Boolean = frame.consumesDrag(transform, drag)

    internal fun gesture(centroid: Offset, pan: Offset, zoom: Float) {
        transform = frame.gesture(transform, centroid, pan, zoom)
    }

    internal suspend fun stop() = mutex.mutate(MutatePriority.UserInput) {}

    internal suspend fun toggle(tap: Offset) = mutex.mutate {
        val start = transform
        val target = frame.doubleTap(start, tap, doubleTapScale)
        animate(0f, 1f, animationSpec = tween()) { fraction, _ ->
            transform = ZoomTransform(lerp(start.scale, target.scale, fraction), lerp(start.offset, target.offset, fraction))
        }
    }

    internal suspend fun fling(velocity: Offset) = mutex.mutate {
        var travelled = Offset.Zero
        AnimationState(Offset.VectorConverter, Offset.Zero, AnimationVector2D(velocity.x, velocity.y))
            .animateDecay(exponentialDecay()) {
                val step = value - travelled
                travelled = value
                val next = frame.clamp(transform.copy(offset = transform.offset + step))
                if (step != Offset.Zero && next == transform) cancelAnimation()
                transform = next
            }
    }

    private companion object {
        const val DEFAULT_DOUBLE_TAP_SCALE = 2.5f
    }
}

@Composable
fun rememberZoomState(contentSize: Size): ZoomState = remember(contentSize) { ZoomState(contentSize) }

fun Modifier.zoomable(state: ZoomState): Modifier = this
    .clipToBounds()
    .onSizeChanged { state.resize(it.toSize()) }
    .pointerInput(state) {
        coroutineScope { detectDoubleTap { tap -> launch { state.toggle(tap) } } }
    }
    .pointerInput(state) { coroutineScope { detectZoomAndPan(state, this) } }
    .graphicsLayer {
        val transform = state.transform
        scaleX = transform.scale
        scaleY = transform.scale
        translationX = transform.offset.x
        translationY = transform.offset.y
    }

private suspend fun PointerInputScope.detectDoubleTap(onDoubleTap: (Offset) -> Unit) = awaitEachGesture {
    if (!awaitTap(awaitFirstDown())) return@awaitEachGesture
    val second = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) { awaitFirstDown() } ?: return@awaitEachGesture
    if (awaitTap(second)) onDoubleTap(second.position)
}

private suspend fun AwaitPointerEventScope.awaitTap(down: PointerInputChange): Boolean {
    while (true) {
        val changes = awaitPointerEvent().changes
        if (changes.fastAny { it.isConsumed || (it.position - down.position).getDistance() > viewConfiguration.touchSlop }) return false
        if (changes.fastAll { !it.pressed }) return true
    }
}

private suspend fun PointerInputScope.detectZoomAndPan(state: ZoomState, scope: CoroutineScope) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    scope.launch(start = CoroutineStart.UNDISPATCHED) { state.stop() }
    val velocity = VelocityTracker().apply { addPointerInputChange(down) }
    var engaged = false
    var pinched = false
    var zoom = 1f
    var travel = Offset.Zero
    do {
        val event = awaitPointerEvent()
        if (event.changes.fastAny { it.isConsumed }) break
        val pressed = event.changes.count { it.pressed }
        pinched = pinched || pressed > 1
        val zoomChange = event.calculateZoom()
        val pan = event.calculatePan()
        if (!engaged) {
            zoom *= zoomChange
            travel += pan
            val zoomMotion = abs(1f - zoom) * event.calculateCentroidSize(useCurrent = false)
            if (zoomMotion > viewConfiguration.touchSlop || travel.getDistance() > viewConfiguration.touchSlop) {
                if (!pinched && !state.consumesDrag(travel)) break
                engaged = true
            }
        }
        val centroid = event.calculateCentroid(useCurrent = false)
        if (engaged && centroid.isSpecified) {
            state.gesture(centroid, pan, zoomChange)
            event.changes.fastForEach { if (it.positionChanged()) it.consume() }
        }
        event.changes.firstOrNull { it.id == down.id }?.let(velocity::addPointerInputChange)
    } while (event.changes.fastAny { it.pressed })
    if (engaged && !pinched) {
        val fling = velocity.calculateVelocity()
        scope.launch { state.fling(Offset(fling.x, fling.y)) }
    }
}
