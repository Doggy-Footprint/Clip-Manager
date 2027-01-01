package com.doggy.clip_manager.feature.audioplayer

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

private const val TICK_MS = 1_000L

internal val SLEEP_LENGTHS: List<Duration> = listOf(15, 30, 45, 60).map { it.minutes }

internal sealed interface Sleep {
    data class In(val remainingMs: Long) : Sleep

    data object AtTheEndOfTheTrack : Sleep
}

internal class AudioEngine(val player: Player, val pauseAtEndOfTrack: (Boolean) -> Unit)

@OptIn(UnstableApi::class)
internal fun ExoPlayer.asEngine() = AudioEngine(this, ::setPauseAtEndOfMediaItems)

internal class SleepTimer(private val scope: CoroutineScope, private val pausePlayback: () -> Unit) : Player.Listener {
    private val _sleep = MutableStateFlow<Sleep?>(null)
    private var counting: Job? = null
    private var switchingTracks = false
    private var pauseAtEndOfTrack: (Boolean) -> Unit = {}

    val sleep: StateFlow<Sleep?> = _sleep.asStateFlow()

    fun follow(engine: AudioEngine) {
        pauseAtEndOfTrack = engine.pauseAtEndOfTrack
        engine.player.addListener(this)
    }

    fun startIn(length: Duration) {
        cancel()
        val deadlineMs = SystemClock.elapsedRealtime() + length.inWholeMilliseconds
        counting = scope.launch {
            while (true) {
                val remainingMs = deadlineMs - SystemClock.elapsedRealtime()
                if (remainingMs <= 0) break
                _sleep.value = Sleep.In(remainingMs)
                delay(minOf(remainingMs, TICK_MS))
            }
            _sleep.value = null
            pausePlayback()
        }
    }

    fun startAtTheEndOfTheTrack() {
        cancel()
        pauseAtEndOfTrack(true)
        _sleep.value = Sleep.AtTheEndOfTheTrack
    }

    fun cancel() {
        counting?.cancel()
        if (_sleep.value == Sleep.AtTheEndOfTheTrack) pauseAtEndOfTrack(false)
        _sleep.value = null
    }

    fun keepWhileSwitching(switch: () -> Unit) {
        switchingTracks = true
        switch()
        switchingTracks = false
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (playWhenReady || switchingTracks) return
        if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST || reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) cancel()
    }
}
