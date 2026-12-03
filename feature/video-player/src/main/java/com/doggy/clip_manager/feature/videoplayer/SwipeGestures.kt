package com.doggy.clip_manager.feature.videoplayer

import android.content.ContentResolver
import android.media.AudioManager
import android.provider.Settings
import android.view.Window
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.core.ui.formatTime
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MIN_BRIGHTNESS = 0.01f
private const val SYSTEM_BRIGHTNESS_MAX = 255f
private const val SYSTEM_BRIGHTNESS_DEFAULT = 128

internal class DeviceLevels(
    private val window: Window?,
    private val audio: AudioManager?,
    private val resolver: ContentResolver,
) {
    private val originalBrightness = window?.attributes?.screenBrightness

    var brightness: Float
        get() = window?.attributes?.screenBrightness?.takeIf { it >= 0f }
            ?: (Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, SYSTEM_BRIGHTNESS_DEFAULT) / SYSTEM_BRIGHTNESS_MAX)
        set(value) {
            val target = window ?: return
            target.attributes = target.attributes.apply { screenBrightness = value }
        }

    val maxVolume: Int get() = audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 0

    var volume: Int
        get() = audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        set(value) {
            audio?.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0)
        }

    fun restoreBrightness() {
        originalBrightness?.let { brightness = it }
    }
}

@Composable
internal fun rememberDeviceLevels(): DeviceLevels {
    val view = LocalView.current
    val levels = remember(view) {
        DeviceLevels(
            window = view.context.findActivity()?.window,
            audio = view.context.getSystemService(AudioManager::class.java),
            resolver = view.context.contentResolver,
        )
    }
    DisposableEffect(levels) { onDispose { levels.restoreBrightness() } }
    return levels
}

internal sealed interface SwipeFeedback {
    data class Brightness(val percent: Int) : SwipeFeedback
    data class Volume(val percent: Int) : SwipeFeedback
    data class Scrub(val deltaMs: Long, val targetMs: Long) : SwipeFeedback
}

internal class SwipeSession(private val levels: DeviceLevels, private val startPositionMs: Long, private val durationMs: Long) {
    private val startBrightness = levels.brightness
    private val startVolume = levels.volume

    fun apply(intent: SwipeIntent): SwipeFeedback = when (intent) {
        is SwipeIntent.Brightness -> {
            val value = (startBrightness + intent.delta).coerceIn(MIN_BRIGHTNESS, 1f)
            levels.brightness = value
            SwipeFeedback.Brightness((value * 100).roundToInt())
        }
        is SwipeIntent.Volume -> {
            val max = levels.maxVolume
            val value = (startVolume + (intent.delta * max).roundToInt()).coerceIn(0, max)
            levels.volume = value
            SwipeFeedback.Volume(if (max > 0) value * 100 / max else 0)
        }
        is SwipeIntent.Scrub -> {
            val target = skipTargetMs(startPositionMs, intent.deltaMs, durationMs)
            SwipeFeedback.Scrub(target - startPositionMs, target)
        }
    }
}

internal fun Modifier.playerSwipeGestures(
    enabled: Boolean,
    onSwipe: (SwipeIntent) -> Unit,
    onSwipeEnd: () -> Unit,
): Modifier = pointerInput(enabled) {
    if (!enabled) return@pointerInput
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val interpreter = SwipeInterpreter(down.position.x, size.width.toFloat(), size.height.toFloat(), viewConfiguration.touchSlop)
        var swiping = false
        try {
            do {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!swiping && change.isConsumed) break
                val total = change.position - down.position
                val intent = if (change.pressed) interpreter.drag(total.x, total.y) else null
                if (intent != null) {
                    swiping = true
                    change.consume()
                    onSwipe(intent)
                }
            } while (change.pressed)
        } finally {
            if (swiping) onSwipeEnd()
        }
    }
}

@Composable
internal fun swipeFeedbackText(feedback: SwipeFeedback): String = when (feedback) {
    is SwipeFeedback.Brightness -> stringResource(R.string.feature_video_player_swipe_brightness, feedback.percent)
    is SwipeFeedback.Volume -> stringResource(R.string.feature_video_player_swipe_volume, feedback.percent)
    is SwipeFeedback.Scrub -> stringResource(
        if (feedback.deltaMs < 0) R.string.feature_video_player_swipe_scrub_back else R.string.feature_video_player_swipe_scrub_forward,
        formatTime(abs(feedback.deltaMs)),
        formatTime(feedback.targetMs),
    )
}
