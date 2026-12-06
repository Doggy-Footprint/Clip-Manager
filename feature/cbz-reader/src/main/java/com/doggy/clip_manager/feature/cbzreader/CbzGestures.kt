package com.doggy.clip_manager.feature.cbzreader

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.min

internal enum class CbzTapZone { Center, Left, Right, PreviewStrip }

internal fun cbzTapZone(
    x: Float,
    y: Float,
    width: Float,
    height: Float,
    stripHeightPx: Float,
    bottomInsetPx: Float,
): CbzTapZone {
    val stripBottom = height - bottomInsetPx
    if (y >= stripBottom - stripHeightPx && y < stripBottom) return CbzTapZone.PreviewStrip
    val half = min(width, height) / 6f
    if (x >= width / 2f - half && x <= width / 2f + half && y >= height / 2f - half && y <= height / 2f + half) {
        return CbzTapZone.Center
    }
    return if (x < width / 2f) CbzTapZone.Left else CbzTapZone.Right
}

internal sealed interface CbzPress {
    data class Tap(val zone: CbzTapZone, val turnsPage: Boolean = false) : CbzPress

    data class Swipe(val dx: Float) : CbzPress
}

internal enum class CbzCommand { Previous, Next, ToggleBar, OpenPreview }

internal enum class CbzDirection { LeftToRight, RightToLeft }

internal fun cbzCommand(press: CbzPress, zoomed: Boolean, swipeThresholdPx: Float, direction: CbzDirection): CbzCommand? =
    when (press) {
        is CbzPress.Tap -> when (press.zone) {
            CbzTapZone.Center -> CbzCommand.ToggleBar
            CbzTapZone.PreviewStrip -> CbzCommand.OpenPreview
            CbzTapZone.Left -> direction.toward(rightSide = false).takeUnless { zoomed }
            CbzTapZone.Right -> direction.toward(rightSide = true).takeUnless { zoomed }
        }
        is CbzPress.Swipe -> when {
            press.dx <= -swipeThresholdPx -> direction.toward(rightSide = true)
            press.dx >= swipeThresholdPx -> direction.toward(rightSide = false)
            else -> null
        }
    }

private fun CbzDirection.toward(rightSide: Boolean): CbzCommand =
    if (rightSide == (this == CbzDirection.LeftToRight)) CbzCommand.Next else CbzCommand.Previous

internal fun Modifier.cbzPresses(
    stripHeightPx: Float,
    bottomInsetPx: Float,
    turnsPage: (CbzTapZone) -> Boolean,
    onPress: (CbzPress) -> Unit,
): Modifier =
    pointerInput(stripHeightPx, bottomInsetPx) {
        fun zoneAt(at: Offset) = cbzTapZone(at.x, at.y, size.width.toFloat(), size.height.toFloat(), stripHeightPx, bottomInsetPx)
        awaitEachGesture {
            val first = awaitPress(awaitFirstDown(requireUnconsumed = false), ::zoneAt, turnsPage) ?: return@awaitEachGesture
            if (first is CbzPress.Swipe || first is CbzPress.Tap && first.turnsPage) {
                onPress(first)
                return@awaitEachGesture
            }
            val secondDown = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
                awaitFirstDown(requireUnconsumed = false)
            }
            if (secondDown == null) {
                onPress(first)
                return@awaitEachGesture
            }
            val second = awaitPress(secondDown, ::zoneAt) { false }
            if (second is CbzPress.Tap) return@awaitEachGesture
            onPress(first)
            second?.let(onPress)
        }
    }

private suspend fun AwaitPointerEventScope.awaitPress(
    down: PointerInputChange,
    zoneAt: (Offset) -> CbzTapZone,
    turnsPage: (CbzTapZone) -> Boolean,
): CbzPress? {
    val zone = zoneAt(down.position)
    var claimed = false
    var last = down.position
    while (true) {
        val beforeChildren = awaitPointerEvent(PointerEventPass.Initial)
        if (beforeChildren.changes.any { it.id == down.id && !it.pressed && it.isConsumed }) return null
        val release = beforeChildren.changes.firstOrNull { it.id == down.id && !it.pressed }
        if (release != null && !claimed && (release.position - down.position).getDistance() <= viewConfiguration.touchSlop && turnsPage(zone)) {
            release.consume()
            return CbzPress.Tap(zone, turnsPage = true)
        }
        val event = awaitPointerEvent()
        claimed = claimed || event.changes.any { it.id != down.id && it.pressed }
        val change = event.changes.firstOrNull { it.id == down.id } ?: return null
        last = change.position
        if (!change.pressed) break
        claimed = claimed || change.isConsumed
    }
    val delta = last - down.position
    return when {
        claimed -> null
        delta.getDistance() <= viewConfiguration.touchSlop -> CbzPress.Tap(zone)
        else -> CbzPress.Swipe(delta.x)
    }
}
