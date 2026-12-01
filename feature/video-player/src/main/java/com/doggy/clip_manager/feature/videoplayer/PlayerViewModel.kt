package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.repository.RecentPlaybackRepository
import com.doggy.clip_manager.core.model.RecentPlayback
import com.doggy.clip_manager.core.model.SeekMode
import com.doggy.clip_manager.core.player.NativePlayer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val RESUME_LOOKUP_LIMIT = 500

@HiltViewModel
class PlayerViewModel @Inject constructor(private val recents: RecentPlaybackRepository) : ViewModel() {
    var path: String? by mutableStateOf(null)
        private set
    var player: NativePlayer by mutableStateOf(NativePlayer())
        private set
    var opened: Boolean by mutableStateOf(false)
        private set
    var durationMs: Long by mutableStateOf(0L)
        private set
    var videoAspectRatio: Float? by mutableStateOf(null)
        private set
    var resumedAtMs: Long? by mutableStateOf(null)
        private set
    internal var repeatMode: RepeatMode by mutableStateOf(RepeatMode.OFF)
    private var startJob: Job? = null

    fun open(newPath: String) {
        if (newPath == path) return
        saveProgress()
        startJob?.cancel()
        player.release()
        val next = NativePlayer()
        val ok = next.open(newPath)
        path = newPath
        player = next
        opened = ok
        durationMs = if (ok) next.durationMs() else 0L
        videoAspectRatio = if (ok && next.videoWidth() > 0 && next.videoHeight() > 0) {
            next.videoWidth().toFloat() / next.videoHeight()
        } else {
            null
        }
        resumedAtMs = null
        if (ok) startJob = viewModelScope.launch { start(next, newPath) }
    }

    fun saveProgress() {
        val current = path ?: return
        val positionMs = player.positionMs()
        if (!opened || positionMs <= 0) return
        viewModelScope.launch { recents.record(RecentPlayback(current, positionMs, System.currentTimeMillis())) }
    }

    private suspend fun start(next: NativePlayer, newPath: String) {
        val last = recents.observeRecent(RESUME_LOOKUP_LIMIT).first().firstOrNull { it.path == newPath }
        val resumeMs = resumePositionMs(last?.lastPositionMs, next.durationMs())
        if (resumeMs > 0) {
            next.seekTo(resumeMs, SeekMode.KEYFRAME)
            resumedAtMs = resumeMs
        }
        next.play()
    }

    override fun onCleared() {
        player.release()
    }
}
