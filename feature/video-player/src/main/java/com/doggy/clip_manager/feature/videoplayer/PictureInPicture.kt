package com.doggy.clip_manager.feature.videoplayer

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.annotation.DrawableRes
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer
import kotlin.math.roundToInt

internal class PictureInPicture(val active: Boolean, val enter: () -> Unit)

private const val ACTION_PREFIX = "com.doggy.clip_manager.feature.videoplayer.PICTURE_IN_PICTURE_"
private const val PICTURE_IN_PICTURE_SKIP_MS = 10_000L
private const val ASPECT_DENOMINATOR = 10_000

private enum class WindowButton {
    SKIP_BACK,
    TOGGLE_PLAYBACK,
    SKIP_FORWARD,
    ;

    val action = ACTION_PREFIX + name
}

private data class ButtonLook(@param:DrawableRes val icon: Int, val label: String)

private val WIDEST_ASPECT = Rational(239, 100)
private val TALLEST_ASPECT = Rational(100, 239)

internal fun pictureInPictureAspect(videoAspect: Float?): Rational? = videoAspect?.takeIf { it > 0f }?.let {
    Rational((it * ASPECT_DENOMINATOR).roundToInt(), ASPECT_DENOMINATOR).coerceIn(TALLEST_ASPECT, WIDEST_ASPECT)
}

@Composable
internal fun rememberInPictureInPicture(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    val activity = LocalContext.current.findActivity() as? ComponentActivity ?: return false
    var active by remember(activity) { mutableStateOf(activity.isInPictureInPictureMode) }
    DisposableEffect(activity) {
        val listener = Consumer<PictureInPictureModeChangedInfo> { active = it.isInPictureInPictureMode }
        activity.addOnPictureInPictureModeChangedListener(listener)
        onDispose { activity.removeOnPictureInPictureModeChangedListener(listener) }
    }
    return active
}

@Composable
internal fun rememberPictureInPicture(
    videoAspect: Float?,
    isPlaying: Boolean,
    onTogglePlayback: () -> Unit,
    onSkip: (deltaMs: Long) -> Unit,
    onActiveChange: (Boolean) -> Unit,
): PictureInPicture? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
    val activity = LocalContext.current.findActivity() as? ComponentActivity ?: return null
    val supported = remember(activity) { activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) }
    if (!supported) return null
    return rememberPictureInPicture(activity, videoAspect, isPlaying, onTogglePlayback, onSkip, onActiveChange)
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
private fun rememberPictureInPicture(
    activity: ComponentActivity,
    videoAspect: Float?,
    isPlaying: Boolean,
    onTogglePlayback: () -> Unit,
    onSkip: (deltaMs: Long) -> Unit,
    onActiveChange: (Boolean) -> Unit,
): PictureInPicture {
    var active by remember(activity) { mutableStateOf(activity.isInPictureInPictureMode) }
    val notifyActive by rememberUpdatedState(onActiveChange)
    DisposableEffect(activity) {
        val listener = Consumer<PictureInPictureModeChangedInfo> { info ->
            active = info.isInPictureInPictureMode
            notifyActive(info.isInPictureInPictureMode)
        }
        activity.addOnPictureInPictureModeChangedListener(listener)
        onDispose { activity.removeOnPictureInPictureModeChangedListener(listener) }
    }

    val onPress by rememberUpdatedState { button: WindowButton ->
        when (button) {
            WindowButton.SKIP_BACK -> onSkip(-PICTURE_IN_PICTURE_SKIP_MS)
            WindowButton.TOGGLE_PLAYBACK -> onTogglePlayback()
            WindowButton.SKIP_FORWARD -> onSkip(PICTURE_IN_PICTURE_SKIP_MS)
        }
    }
    DisposableEffect(activity) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                WindowButton.entries.firstOrNull { it.action == intent.action }?.let(onPress)
            }
        }
        val pressed = IntentFilter().apply { WindowButton.entries.forEach { addAction(it.action) } }
        ContextCompat.registerReceiver(activity, receiver, pressed, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { activity.unregisterReceiver(receiver) }
    }

    val looks = mapOf(
        WindowButton.SKIP_BACK to ButtonLook(R.drawable.feature_video_player_pip_replay10, stringResource(R.string.feature_video_player_pip_back)),
        WindowButton.TOGGLE_PLAYBACK to if (isPlaying) {
            ButtonLook(R.drawable.feature_video_player_pip_pause, stringResource(R.string.feature_video_player_pause))
        } else {
            ButtonLook(R.drawable.feature_video_player_pip_play, stringResource(R.string.feature_video_player_play))
        },
        WindowButton.SKIP_FORWARD to ButtonLook(R.drawable.feature_video_player_pip_forward10, stringResource(R.string.feature_video_player_pip_forward)),
    )
    val params = remember(activity, videoAspect, isPlaying, looks) {
        pictureInPictureParams(activity, pictureInPictureAspect(videoAspect), isPlaying, looks)
    }
    DisposableEffect(activity, params) {
        activity.setPictureInPictureParams(params)
        onDispose {}
    }
    DisposableEffect(activity) {
        onDispose { activity.setPictureInPictureParams(idlePictureInPictureParams()) }
    }

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        val playing by rememberUpdatedState(isPlaying)
        val latestParams by rememberUpdatedState(params)
        DisposableEffect(activity) {
            val enterWhilePlaying = Runnable { if (playing) activity.enterPictureInPictureMode(latestParams) }
            activity.addOnUserLeaveHintListener(enterWhilePlaying)
            onDispose { activity.removeOnUserLeaveHintListener(enterWhilePlaying) }
        }
    }

    return PictureInPicture(active) { activity.enterPictureInPictureMode(params) }
}

@RequiresApi(Build.VERSION_CODES.O)
private fun pictureInPictureParams(
    context: Context,
    aspect: Rational?,
    isPlaying: Boolean,
    looks: Map<WindowButton, ButtonLook>,
): PictureInPictureParams {
    val actions = looks.map { (button, look) ->
        val press = PendingIntent.getBroadcast(context, 0, Intent(button.action).setPackage(context.packageName), PendingIntent.FLAG_IMMUTABLE)
        RemoteAction(Icon.createWithResource(context, look.icon), look.label, look.label, press)
    }
    return PictureInPictureParams.Builder()
        .setAspectRatio(aspect)
        .setActions(actions)
        .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setAutoEnterEnabled(isPlaying) }
        .build()
}

@RequiresApi(Build.VERSION_CODES.O)
private fun idlePictureInPictureParams(): PictureInPictureParams = PictureInPictureParams.Builder()
    .setActions(emptyList())
    .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setAutoEnterEnabled(false) }
    .build()
