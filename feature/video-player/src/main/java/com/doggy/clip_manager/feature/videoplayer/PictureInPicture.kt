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

private const val TOGGLE_PLAYBACK = "com.doggy.clip_manager.feature.videoplayer.PICTURE_IN_PICTURE_TOGGLE_PLAYBACK"
private const val ASPECT_DENOMINATOR = 10_000
private val WIDEST_ASPECT = Rational(239, 100)
private val TALLEST_ASPECT = Rational(100, 239)

internal fun pictureInPictureAspect(videoAspect: Float?): Rational? = videoAspect?.takeIf { it > 0f }?.let {
    Rational((it * ASPECT_DENOMINATOR).roundToInt(), ASPECT_DENOMINATOR).coerceIn(TALLEST_ASPECT, WIDEST_ASPECT)
}

@Composable
internal fun rememberPictureInPicture(
    videoAspect: Float?,
    isPlaying: Boolean,
    onTogglePlayback: () -> Unit,
    onActiveChange: (Boolean) -> Unit,
): PictureInPicture? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
    val activity = LocalContext.current.findActivity() as? ComponentActivity ?: return null
    val supported = remember(activity) { activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) }
    if (!supported) return null
    return rememberPictureInPicture(activity, videoAspect, isPlaying, onTogglePlayback, onActiveChange)
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
private fun rememberPictureInPicture(
    activity: ComponentActivity,
    videoAspect: Float?,
    isPlaying: Boolean,
    onTogglePlayback: () -> Unit,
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

    val togglePlayback by rememberUpdatedState(onTogglePlayback)
    DisposableEffect(activity) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = togglePlayback()
        }
        ContextCompat.registerReceiver(activity, receiver, IntentFilter(TOGGLE_PLAYBACK), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { activity.unregisterReceiver(receiver) }
    }

    val toggleLabel = stringResource(if (isPlaying) R.string.feature_video_player_pause else R.string.feature_video_player_play)
    val params = remember(activity, videoAspect, isPlaying, toggleLabel) {
        pictureInPictureParams(activity, pictureInPictureAspect(videoAspect), isPlaying, toggleLabel)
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
private fun pictureInPictureParams(context: Context, aspect: Rational?, isPlaying: Boolean, toggleLabel: String): PictureInPictureParams {
    val icon = Icon.createWithResource(
        context,
        if (isPlaying) R.drawable.feature_video_player_pip_pause else R.drawable.feature_video_player_pip_play,
    )
    val toggle = PendingIntent.getBroadcast(context, 0, Intent(TOGGLE_PLAYBACK).setPackage(context.packageName), PendingIntent.FLAG_IMMUTABLE)
    return PictureInPictureParams.Builder()
        .setAspectRatio(aspect)
        .setActions(listOf(RemoteAction(icon, toggleLabel, toggleLabel, toggle)))
        .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setAutoEnterEnabled(isPlaying) }
        .build()
}

@RequiresApi(Build.VERSION_CODES.O)
private fun idlePictureInPictureParams(): PictureInPictureParams = PictureInPictureParams.Builder()
    .setActions(emptyList())
    .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setAutoEnterEnabled(false) }
    .build()
