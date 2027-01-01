package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.operation.NameChange
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.data.repository.RecentPlaybackRepository
import com.doggy.clip_manager.core.data.settings.AppSettingsRepository
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.RecentPlayback
import com.doggy.clip_manager.core.model.ViewerBackground
import com.doggy.clip_manager.feature.videoplayer.engine.SeekMode
import com.doggy.clip_manager.feature.videoplayer.engine.videoDurations
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import kotlin.random.Random

@HiltViewModel
class PlayerViewModel @Inject internal constructor(
    private val identities: MediaIdentityRepository,
    private val recents: RecentPlaybackRepository,
    private val speedSession: PlaybackSpeedSession,
    private val settingsRepository: PlayerSettingsRepository,
    mergedVideos: MergedVideos,
    appSettings: AppSettingsRepository,
    sound: SoundFocus,
) : ViewModel() {
    var path: String? by mutableStateOf(null)
        private set
    var session: Int by mutableIntStateOf(0)
        private set
    internal var settings: PlayerSettings by mutableStateOf(PlayerSettings())
        private set
    internal val playback = TimelinePlayer(viewModelScope, { speedSession.speed }, sound, onFileLeft = ::record, onFileEntered = ::followPlayback)
    internal val seeking = Seeking(playback)
    internal val tracks = TrackSession(viewModelScope) { playback.player }
    internal val background: StateFlow<ViewerBackground> =
        appSettings.viewerBackground.stateIn(viewModelScope, SharingStarted.Eagerly, ViewerBackground.DARK_CHARCOAL)
    internal val speed: Float get() = speedSession.speed
    internal val hasPrevious: Boolean get() = order.hasPrevious
    internal val hasNext: Boolean get() = order.hasNext
    private val random = Random.Default
    private val groups = MutableStateFlow<VideoGroups?>(null)
    private var queue: PlayQueue? = null
    private var order: PlayOrder by mutableStateOf(PlayOrder())
    private var playJob: Job? = null
    private var startsPaused = false

    internal val mergedGroup: VideoGroup?
        get() = path?.takeIf { queue?.request is OpenRequest.Video }?.let { path ->
            groups.value?.run { withContent(playback.file?.fingerprint) ?: containing(path) }
        }

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect {
                settings = it
                refreshOrder()
            }
        }
        viewModelScope.launch {
            mergedVideos.observe().collect {
                groups.value = it
                refreshOrder()
            }
        }
    }

    internal fun open(newPath: String, newQueue: PlayQueue? = null) {
        queue = newQueue
        if (newPath != path) {
            leave()
            path = newPath
            session++
            startsPaused = false
            playback.open(newPath)
            seeking.reset()
            tracks.open(newPath)
            playJob = viewModelScope.launch { start(newPath) }
        }
        refreshOrder()
    }

    fun close() {
        leave()
        path = null
        queue = null
        order = PlayOrder()
    }

    internal fun play() = playback.play()

    internal fun pause() {
        startsPaused = true
        playback.pause()
    }

    internal fun togglePlayback() = playback.togglePlayback()

    internal fun playNext() {
        order.next(random)?.let(::moveTo)
    }

    internal fun playPrevious() {
        order.previous()?.let(::moveTo)
    }

    internal fun finish() {
        when (endAction(settings.repeat, order.hasNextInRound)) {
            EndAction.STOP -> playback.pause()
            EndAction.REPLAY -> replay()
            EndAction.NEXT -> playNext()
            EndAction.FIRST -> if (order.anotherRound(random)?.let(::moveTo) != true) replay()
        }
    }

    internal fun change(edit: PlayerSettings.() -> PlayerSettings) {
        viewModelScope.launch { settingsRepository.update(edit) }
    }

    internal fun changeSpeed(value: Float) {
        speedSession.speed = value
        playback.setSpeed(value)
    }

    internal suspend fun rename(file: File, change: suspend () -> NameChange): NameChange = withContext(NonCancellable) {
        change().also { if (it is NameChange.Done) follow(file.path, it.file.path) }
    }

    fun saveProgress() {
        if (playback.opened) playback.destination()?.let(::record)
    }

    private fun follow(from: String, to: String) {
        playback.rename(from, to)
        if (path == from) path = to
        val old = OpenRequest.Video(from)
        val new = OpenRequest.Video(to)
        order = order.replacing(old, new)
        queue = queue?.run { open(if (request == old) new else request, requests.replacing(old, new)) ?: this }
    }

    private fun leave() {
        saveProgress()
        playJob?.cancel()
        tracks.close()
        playback.close()
    }

    private suspend fun start(openedPath: String) {
        playback.identify(identities.resolve(openedPath))
        refreshOrder()
        if (!playback.opened) return
        var started = false
        groups.filterNotNull().map { mergedGroup }.distinctUntilChanged().collectLatest { group ->
            if (playback.rearrange(if (group == null) Timeline(listOfNotNull(playback.file)) else timelineOf(group))) seeking.forget()
            if (started) return@collectLatest
            resume()
            if (!startsPaused) playback.play()
            started = true
        }
    }

    private suspend fun timelineOf(group: VideoGroup): Timeline {
        val known = playback.timeline.files.associateBy { it.fingerprint }
        val lengths = videoDurations(group.files.filter { it.fingerprint !in known }.map(::pathOf))
        val files = group.files.mapNotNull { file ->
            val path = pathOf(file)
            known[file.fingerprint]?.copy(path = path) ?: lengths[path]?.let { TimelineFile(path, it, file.fingerprint) }
        }
        return Timeline(files)
    }

    private suspend fun resume() {
        val timeline = playback.timeline
        val opened = playback.fileIndex
        val resumable = if (opened == 0) timeline.files else listOf(timeline.files[opened])
        val (file, last) = resumable
            .mapNotNull { file -> recents.latest(file.path, file.fingerprint)?.let { file to it } }
            .maxByOrNull { (_, last) -> last.playedAtMs } ?: return
        val startMs = timeline.startOf(opened)
        val lengthMs = if (opened == 0) timeline.durationMs else file.durationMs
        val lastMs = timeline.groupPosition(FilePosition(timeline.files.indexOf(file), last.lastPositionMs))
        val resumeMs = resumePositionMs(lastMs - startMs, lengthMs)
        if (resumeMs <= 0) return
        seeking.resumedFrom(startMs)
        playback.seekTo(startMs + resumeMs, SeekMode.EXACT)
    }

    private fun followPlayback() {
        val entered = playback.file?.path ?: return
        path = entered
        tracks.continueInto(entered)
        queue = queue?.run { open(OpenRequest.Video(entered), requests.withGroupsTogether(::filesOf)) ?: this }
    }

    private fun moveTo(next: PlayOrder): Boolean {
        val item = next.current ?: return false
        val moved = queue?.run { open(item, requests.withGroupsTogether(::filesOf)) } != null
        if (moved) order = next
        return moved
    }

    private fun refreshOrder() {
        val shown = queue ?: return
        val items = shown.requests.oncePerGroup(::filesOf)
        val current = filesOf(shown.request)?.first() ?: shown.request
        order = when {
            !settings.shuffle -> PlayOrder.listed(items, current)
            order.isShuffleOf(items, current) -> order
            else -> PlayOrder.shuffle(items, current, random)
        }
    }

    private fun filesOf(request: OpenRequest): List<OpenRequest>? {
        if (request !is OpenRequest.Video) return null
        val group = if (request.path == path) mergedGroup else groups.value?.containing(request.path)
        return group?.files?.map { OpenRequest.Video(pathOf(it)) }
    }

    private fun pathOf(file: GroupedFile): String {
        val playing = playback.file
        if (playing != null && file.fingerprint == playing.fingerprint) return playing.path
        return file.pathNear(path?.let { File(it).parent })
    }

    private fun replay() = playback.seekTo(0L, SeekMode.EXACT)

    private fun record(place: FilePlace) {
        if (place.positionMs <= 0) return
        val playback = RecentPlayback(place.file.path, place.positionMs, System.currentTimeMillis(), place.file.fingerprint)
        viewModelScope.launch { withContext(NonCancellable) { recents.record(playback) } }
    }

    override fun onCleared() = playback.close()
}
