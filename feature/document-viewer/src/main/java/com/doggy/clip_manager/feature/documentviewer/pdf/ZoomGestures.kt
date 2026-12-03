package com.doggy.clip_manager.feature.documentviewer.pdf

import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Velocity
import kotlin.math.abs

internal fun Modifier.zoomAndPan(state: PdfZoomState): Modifier = this
    .pointerInput(state) { detectTapGestures(onDoubleTap = state::toggleZoom) }
    .pointerInput(state) { detectPanAndZoom(state) }

private suspend fun PointerInputScope.detectPanAndZoom(state: PdfZoomState) {
    val decay = splineBasedDecay<Offset>(this)
    val maxVelocity = Velocity(viewConfiguration.maximumFlingVelocity, viewConfiguration.maximumFlingVelocity)
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        state.stop()
        val velocity = VelocityTracker()
        var moving = false
        var slopZoom = 1f
        var slopPan = Offset.Zero
        var travelled = Offset.Zero
        do {
            val event = awaitPointerEvent()
            val zoom = event.calculateZoom()
            val pan = event.calculatePan()
            if (!moving) {
                slopZoom *= zoom
                slopPan += pan
                val zoomMotion = abs(1 - slopZoom) * event.calculateCentroidSize(useCurrent = false)
                moving = zoomMotion > viewConfiguration.touchSlop || slopPan.getDistance() > viewConfiguration.touchSlop
            }
            if (moving) {
                val centroid = event.calculateCentroid(useCurrent = false)
                if (zoom != 1f && centroid.isSpecified) state.zoomBy(zoom, centroid)
                if (pan != Offset.Zero) state.panBy(pan)
                event.changes.forEach { if (it.positionChanged()) it.consume() }
            }
            travelled += pan
            velocity.addPosition(event.changes.first().uptimeMillis, travelled)
        } while (event.changes.any { it.pressed })
        if (moving) state.fling(velocity.calculateVelocity(maxVelocity), decay)
    }
}
