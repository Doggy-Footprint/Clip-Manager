package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.doggy.clip_manager.feature.videoplayer.engine.MediaTrack
import com.doggy.clip_manager.feature.videoplayer.engine.NativePlayer
import com.doggy.clip_manager.feature.videoplayer.engine.TrackKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

internal class TrackSession(private val scope: CoroutineScope, private val player: () -> NativePlayer) {
    private var tracks: List<MediaTrack> by mutableStateOf(emptyList())
    private var audioTrack: Int? by mutableStateOf(null)
    private var sidecarSubtitles: List<ExternalSubtitles> by mutableStateOf(emptyList())
    private var pickedSubtitles: Map<String, List<ExternalSubtitles>> by mutableStateOf(emptyMap())
    private val externalSubtitles: List<ExternalSubtitles> get() = sidecarSubtitles + pickedSubtitles.values.flatten()
    private var turnedOff = false
    private var sidecarJob: Job? = null
    private var pickJob: Job? = null

    var subtitle: SubtitleChoice by mutableStateOf(SubtitleChoice.Off)
        private set
    var subtitleOffsetMs: Long by mutableLongStateOf(0L)
    var fileFailure: SubtitleFileFailure? by mutableStateOf(null)
        private set

    val choices: TrackChoices
        get() = TrackChoices(
            audio = tracks.filter { it.kind == TrackKind.AUDIO },
            selectedAudio = audioTrack,
            subtitles = tracks.filter { it.kind == TrackKind.SUBTITLE },
            externalSubtitles = externalSubtitles,
            subtitle = subtitle,
            subtitleOffsetMs = subtitleOffsetMs,
        )

    fun open(path: String) {
        turnedOff = false
        load(path)
    }

    fun continueInto(path: String) {
        val language = tracks.firstOrNull { it.streamIndex == audioTrack }?.language
        load(path)
        val spoken = choices.audio.firstOrNull { it.playable && language != null && it.language == language } ?: return
        if (spoken.streamIndex != audioTrack) selectAudio(spoken.streamIndex)
    }

    fun close() {
        sidecarJob?.cancel()
        pickJob?.cancel()
    }

    fun selectAudio(streamIndex: Int) {
        if (player().selectAudioTrack(streamIndex)) audioTrack = streamIndex
    }

    fun chooseSubtitle(choice: SubtitleChoice) {
        turnedOff = choice == SubtitleChoice.Off
        subtitle = choice
    }

    fun addSubtitleFile(read: () -> SubtitleFile) {
        pickJob?.cancel()
        pickJob = scope.launch {
            when (val file = withContext(Dispatchers.IO) { read() }) {
                is SubtitleFileFailure -> fileFailure = file
                is SubtitleFile.Loaded -> {
                    val ranked = file.subtitles.sortedByLanguage(Locale.getDefault().language)
                    pickedSubtitles = pickedSubtitles + (file.uri to ranked)
                    chooseSubtitle(SubtitleChoice.External(ranked.first().key))
                }
            }
        }
    }

    fun consumeFileFailure() {
        fileFailure = null
    }

    fun subtitleNow(): String? = subtitleAt(player().positionMs())

    fun subtitleAt(positionMs: Long): String? {
        val cueMs = positionMs - subtitleOffsetMs
        return when (val choice = subtitle) {
            SubtitleChoice.Off -> null
            is SubtitleChoice.External -> externalSubtitles.firstOrNull { it.key == choice.key }?.track?.textAt(cueMs)
            is SubtitleChoice.Embedded -> player().subtitleText(choice.streamIndex, cueMs)
        }
    }

    private fun load(path: String) {
        close()
        tracks = player().tracks()
        audioTrack = player().audioTrack()
        sidecarSubtitles = emptyList()
        pickedSubtitles = emptyMap()
        subtitleOffsetMs = 0L
        fileFailure = null
        subtitle = if (turnedOff) SubtitleChoice.Off else preferredSubtitle(choices.subtitles, Locale.getDefault().language)
        sidecarJob = scope.launch {
            sidecarSubtitles = withContext(Dispatchers.IO) { loadSidecarSubtitles(path, Locale.getDefault().language) }
            val preferred = sidecarSubtitles.firstOrNull() ?: return@launch
            if (!turnedOff) subtitle = SubtitleChoice.External(preferred.key)
        }
    }
}
