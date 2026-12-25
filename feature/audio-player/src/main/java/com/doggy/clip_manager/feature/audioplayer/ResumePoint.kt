package com.doggy.clip_manager.feature.audioplayer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.media3.common.Player

internal data class ResumePoint(
    val mediaId: String,
    val positionMs: Long,
    val playing: Boolean,
    val speed: Float,
    val repeat: RepeatMode,
    val shuffle: Boolean,
)

private fun Player.resumePoint(): ResumePoint? = currentMediaItem?.let {
    ResumePoint(it.mediaId, currentPosition, playWhenReady, playbackParameters.speed, RepeatMode.of(repeatMode), shuffleModeEnabled)
}

private class Restored(val point: ResumePoint?)

@Composable
internal fun rememberSavedResumePoint(playback: AudioPlayback): ResumePoint? = rememberSaveable(
    saver = Saver<Restored, List<Any>>(
        save = { playback.player?.resumePoint()?.run { listOf(mediaId, positionMs, playing, speed, repeat.name, shuffle) } },
        restore = { Restored(ResumePoint(it[0] as String, it[1] as Long, it[2] as Boolean, it[3] as Float, RepeatMode.valueOf(it[4] as String), it[5] as Boolean)) },
    ),
) { Restored(null) }.point
