package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.repository.RecentPlaybackRepository
import com.doggy.clip_manager.core.model.RecentPlayback
import com.doggy.clip_manager.feature.videoplayer.engine.MediaTrack
import com.doggy.clip_manager.feature.videoplayer.engine.NativePlayer
import com.doggy.clip_manager.feature.videoplayer.engine.SeekMode
import com.doggy.clip_manager.feature.videoplayer.engine.TrackKind
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject

private const val RESUME_LOOKUP_LIMIT = 500

@HiltViewModel
class PlayerViewModel @Inject internal constructor(
    private val recents: RecentPlaybackRepository,
    private val speedSession: PlaybackSpeedSession,
) : ViewModel() {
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
    var isPlaying: Boolean by mutableStateOf(false)
        private set
    internal var repeatMode: RepeatMode by mutableStateOf(RepeatMode.OFF)
    private var tracks: List<MediaTrack> by mutableStateOf(emptyList())
    private var audioTrack: Int? by mutableStateOf(null)
    private var sidecarSubtitles: List<ExternalSubtitles> by mutableStateOf(emptyList())
    private var pickedSubtitles: Map<String, List<ExternalSubtitles>> by mutableStateOf(emptyMap())
    private val externalSubtitles: List<ExternalSubtitles> get() = sidecarSubtitles + pickedSubtitles.values.flatten()
    internal var subtitleChoice: SubtitleChoice by mutableStateOf(SubtitleChoice.Off)
    internal var subtitleOffsetMs: Long by mutableLongStateOf(0L)
    internal var subtitleFileFailure: SubtitleFileFailure? by mutableStateOf(null)
        private set
    internal val trackChoices: TrackChoices
        get() = TrackChoices(
            audio = tracks.filter { it.kind == TrackKind.AUDIO },
            selectedAudio = audioTrack,
            subtitles = tracks.filter { it.kind == TrackKind.SUBTITLE },
            externalSubtitles = externalSubtitles,
            subtitle = subtitleChoice,
            subtitleOffsetMs = subtitleOffsetMs,
        )
    internal val speed: Float get() = speedSession.speed
    private var startJob: Job? = null
    private var subtitleJob: Job? = null
    private var subtitleFileJob: Job? = null

    fun open(newPath: String) {
        if (newPath == path) return
        close()
        val next = NativePlayer()
        val ok = next.open(newPath)
        path = newPath
        player = next
        isPlaying = false
        opened = ok
        durationMs = if (ok) next.durationMs() else 0L
        videoAspectRatio = if (ok && next.videoWidth() > 0 && next.videoHeight() > 0) {
            next.videoWidth().toFloat() / next.videoHeight()
        } else {
            null
        }
        resumedAtMs = null
        tracks = if (ok) next.tracks() else emptyList()
        audioTrack = if (ok) next.audioTrack() else null
        sidecarSubtitles = emptyList()
        pickedSubtitles = emptyMap()
        subtitleChoice = preferredSubtitle(trackChoices.subtitles, Locale.getDefault().language)
        subtitleOffsetMs = 0L
        subtitleFileFailure = null
        if (!ok) return
        next.setSpeed(speed)
        startJob = viewModelScope.launch { start(next, newPath) }
        subtitleJob = viewModelScope.launch {
            sidecarSubtitles = withContext(Dispatchers.IO) { loadSidecarSubtitles(newPath, Locale.getDefault().language) }
            val preferred = sidecarSubtitles.firstOrNull() ?: return@launch
            subtitleChoice = SubtitleChoice.External(preferred.key)
        }
    }

    fun close() {
        saveProgress()
        startJob?.cancel()
        subtitleJob?.cancel()
        subtitleFileJob?.cancel()
        player.release()
        isPlaying = false
        path = null
    }

    internal fun play() {
        player.play()
        isPlaying = player.isPlaying()
    }

    internal fun pause() {
        player.pause()
        isPlaying = player.isPlaying()
    }

    internal fun togglePlayback() {
        if (isPlaying) return pause()
        if (player.isEnded()) player.seekTo(0, SeekMode.EXACT)
        play()
    }

    internal fun finish(queue: PlayQueue?) {
        when (endAction(repeatMode, queue?.has(1) == true)) {
            EndAction.STOP -> pause()
            EndAction.REPLAY -> player.seekTo(0, SeekMode.EXACT)
            EndAction.NEXT -> queue?.move(1)
            EndAction.FIRST -> if (queue?.moveToFirst() != true) player.seekTo(0, SeekMode.EXACT)
        }
    }

    internal fun selectAudioTrack(streamIndex: Int) {
        if (player.selectAudioTrack(streamIndex)) audioTrack = streamIndex
    }

    internal fun addSubtitleFile(read: () -> SubtitleFile) {
        subtitleFileJob?.cancel()
        subtitleFileJob = viewModelScope.launch {
            when (val file = withContext(Dispatchers.IO) { read() }) {
                is SubtitleFileFailure -> subtitleFileFailure = file
                is SubtitleFile.Loaded -> {
                    val ranked = file.subtitles.sortedByLanguage(Locale.getDefault().language)
                    pickedSubtitles = pickedSubtitles + (file.uri to ranked)
                    subtitleChoice = SubtitleChoice.External(ranked.first().key)
                }
            }
        }
    }

    internal fun consumeSubtitleFileFailure() {
        subtitleFileFailure = null
    }

    internal fun subtitleAt(positionMs: Long): String? {
        val cueMs = positionMs - subtitleOffsetMs
        return when (val choice = subtitleChoice) {
            SubtitleChoice.Off -> null
            is SubtitleChoice.External -> externalSubtitles.firstOrNull { it.key == choice.key }?.track?.textAt(cueMs)
            is SubtitleChoice.Embedded -> player.subtitleText(choice.streamIndex, cueMs)
        }
    }

    internal fun changeSpeed(value: Float) {
        speedSession.speed = value
        player.setSpeed(value)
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
            next.seekTo(resumeMs, SeekMode.EXACT)
            resumedAtMs = resumeMs
        }
        play()
    }

    override fun onCleared() {
        player.release()
    }
}
