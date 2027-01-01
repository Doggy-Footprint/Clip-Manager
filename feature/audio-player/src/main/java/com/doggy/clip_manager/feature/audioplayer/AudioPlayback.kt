package com.doggy.clip_manager.feature.audioplayer

import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.extension.OpenRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

private const val POSITION_POLL_MS = 200L
internal const val SAVE_EVERY_MS = 10_000L

@Singleton
internal class AudioPlayback(
    private val context: Context,
    private val library: TrackLibrary,
    private val voices: VoiceArchives,
    private val newEngine: () -> AudioEngine,
) : AudioControls {
    @Inject
    constructor(@ApplicationContext context: Context, library: TrackLibrary, voices: VoiceArchives, sources: SourceReader) :
        this(context, library, voices, { queuePlayer(context, sources::localFile).asEngine() })

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val sleepTimer = SleepTimer(scope, ::pause)
    private val moves = MutableStateFlow(0)
    private val _state = MutableStateFlow<NowPlaying?>(null)
    private val chosenSubtitle = MutableStateFlow<Subtitle?>(null)
    private var queue: List<OpenRequest.File> = emptyList()
    private var tracks = QueueTracks()
    private var track: Track? = null
    private var details = TrackDetails()
    private var voice = TrackVoice()
    private var seekedWhileFollowing = false
    private var following: Job? = null
    private var saving: Job? = null

    val state: StateFlow<NowPlaying?> = _state.asStateFlow()
    val screenOpen = MutableStateFlow(false)
    val appVisible = MutableStateFlow(false)
    var player: Player? = null
        private set

    @kotlin.OptIn(ExperimentalCoroutinesApi::class)
    val positionMs: Flow<Long> = combine(state.map { it?.playback is PlaybackState.Playing }.distinctUntilChanged(), moves) { playing, _ -> playing }
        .transformLatest { playing ->
            do {
                emit(player?.currentPosition ?: 0L)
                delay(POSITION_POLL_MS)
            } while (playing)
        }

    private val events = object : Player.Listener {
        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) orderTracks()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = orderTracks()

        override fun onPlayerError(error: PlaybackException) = mark(unreadable = true)

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) mark(unreadable = false)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && reason != Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) return
            queue.firstOrNull { it.mediaId == mediaItem?.mediaId }?.let { follow(it) }
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            moves.value++
            val left = oldPosition.mediaItemIndex != newPosition.mediaItemIndex
            when {
                reason == Player.DISCONTINUITY_REASON_REMOVE -> Unit
                left || reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION ->
                    save(oldPosition.positionMs, durationOf(oldPosition.mediaItemIndex))
                reason == Player.DISCONTINUITY_REASON_SEEK -> {
                    seekedWhileFollowing = true
                    saveCurrent()
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) saveCurrent()
        }

        override fun onEvents(player: Player, events: Player.Events) = publish()
    }

    fun show(queue: List<OpenRequest.File>, request: OpenRequest.File, saved: ResumePoint? = null) {
        if (request.isWork) return
        val showing = _state.value
        if (showing?.current?.mediaId == request.mediaId && showing.queue.map { it.mediaId } == queue.map { it.mediaId }) return
        val resume = saved?.takeIf { player == null && it.mediaId == request.mediaId }
        saveCurrent()
        stopFollowing()
        this.queue = queue
        tracks = tracks.copy(unreadable = tracks.unreadable intersect queue.map { it.mediaId }.toSet())
        val player = player ?: start()
        resume?.let {
            player.setPlaybackSpeed(it.speed)
            player.repeatMode = it.repeat.playerMode
            player.shuffleModeEnabled = it.shuffle
        }
        sleepTimer.keepWhileSwitching { player.playWhenReady = false }
        val playable = queue.filterNot { it.isWork }
        player.setMediaItems(playable.map { it.mediaItem() }, playable.indexOf(request), resume?.positionMs ?: C.TIME_UNSET)
        player.prepare()
        follow(request, resumes = resume == null, plays = resume?.playing ?: true)
        moves.value++
    }

    @OptIn(UnstableApi::class)
    fun play(track: OpenRequest.File) {
        val player = player ?: return
        when (val index = player.indexOf(track)) {
            C.INDEX_UNSET -> Unit
            player.currentMediaItemIndex -> Util.handlePlayButtonAction(player)
            else -> player.seekToDefaultPosition(index)
        }
    }

    fun move(track: OpenRequest.File, to: Int) {
        val player = player?.takeUnless { it.shuffleModeEnabled } ?: return
        val from = player.indexOf(track)
        val target = tracks.inPlayOrder.getOrNull(to)?.let(player::indexOf) ?: return
        if (from == C.INDEX_UNSET || target == C.INDEX_UNSET || from == target) return
        queue = tracks.inPlayOrder.moved(track, to) + queue.filter { it.isWork }
        player.moveMediaItem(from, target)
        publish()
    }

    fun remove(track: OpenRequest.File) {
        val player = player ?: return
        val index = player.indexOf(track)
        when {
            index == C.INDEX_UNSET -> return
            player.mediaItemCount == 1 -> return close()
            index != player.currentMediaItemIndex -> {
                queue = queue - track
                player.removeMediaItem(index)
            }
            else -> removeCurrent(player, track)
        }
        publish()
    }

    fun minimize() {
        screenOpen.value = false
    }

    fun pause() {
        player?.pause()
    }

    fun close() {
        val player = player ?: return
        sleepTimer.cancel()
        saveCurrent()
        stopFollowing()
        saving?.cancel()
        player.removeListener(events)
        player.stop()
        player.clearMediaItems()
        player.release()
        this.player = null
        queue = emptyList()
        tracks = QueueTracks()
        _state.value = null
    }

    fun toggleFavorite() {
        val fingerprint = track?.fingerprint ?: return
        val favorite = !details.favorite
        scope.launch { library.setFavorite(fingerprint, favorite) }
    }

    fun chooseSubtitle(subtitle: Subtitle) {
        chosenSubtitle.value = subtitle
    }

    fun addBookmark() {
        val fingerprint = track?.fingerprint ?: return
        val positionMs = player?.currentPosition ?: return
        scope.launch { library.addBookmark(fingerprint, positionMs) }
    }

    fun removeBookmark(id: Long) {
        scope.launch { library.removeBookmark(id) }
    }

    fun renameBookmark(id: Long, note: String) {
        scope.launch { library.renameBookmark(id, note) }
    }

    private fun removeCurrent(player: Player, track: OpenRequest.File) {
        if (!player.hasNextMediaItem() || player.playbackState == Player.STATE_ENDED) player.pause()
        saveCurrent()
        stopFollowing()
        queue = queue - track
        player.withoutRepeatingOne { removeMediaItem(currentMediaItemIndex) }
        if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition()
        if (player.playerError != null) player.prepare()
        queue.firstOrNull { it.mediaId == player.currentMediaItem?.mediaId }?.let { follow(it) }
    }

    @OptIn(UnstableApi::class)
    override fun toggle() {
        player?.let(Util::handlePlayPauseButtonAction)
    }

    override fun seekTo(positionMs: Long) {
        val player = player ?: return
        if (player.playbackState == Player.STATE_ENDED) player.pause()
        player.seekTo(positionMs)
    }

    override fun previous() {
        player?.seekToPrevious()
    }

    override fun next() {
        player?.seekToNext()
    }

    override fun cycleRepeat() {
        player?.run { repeatMode = RepeatMode.of(repeatMode).next().playerMode }
    }

    override fun toggleShuffle() {
        player?.run { shuffleModeEnabled = !shuffleModeEnabled }
    }

    override fun setSpeed(speed: Float) {
        player?.setPlaybackSpeed(speed)
    }

    private fun start(): Player = newEngine().also(sleepTimer::follow).player.also { player ->
        this.player = player
        player.addListener(events)
        saving = scope.launch {
            while (true) {
                delay(SAVE_EVERY_MS)
                if (player.isPlaying) saveCurrent()
            }
        }
        context.startService(Intent(context, AudioPlaybackService::class.java))
    }

    private fun follow(request: OpenRequest.File, resumes: Boolean = true, plays: Boolean? = null) {
        stopFollowing()
        following = scope.launch {
            launch { followVoice(request) }
            val found = library.identify(request.source)
            if (found != null && resumes) resume(found)
            track = found
            plays?.let { player?.playWhenReady = it }
            library.observeDetails(found?.fingerprint).collect {
                details = it
                describe(request)
                publish()
            }
        }
        publish()
    }

    private suspend fun followVoice(request: OpenRequest.File) = voices.observeVoice(request.source, chosenSubtitle).collectLatest { found ->
        voice = found
        describe(request)
        publish()
        if (found.lines.isNotEmpty()) positionMs.map { found.lines.indexAt(it) }.distinctUntilChanged().collect { publish() }
    }

    private suspend fun resume(track: Track) {
        val positionMs = library.savedPosition(track)
        if (positionMs > 0 && !seekedWhileFollowing) player?.seekTo(positionMs)
    }

    private fun stopFollowing() {
        following?.cancel()
        track = null
        details = TrackDetails()
        voice = TrackVoice()
        seekedWhileFollowing = false
    }

    private fun describe(request: OpenRequest.File) {
        val player = player ?: return
        val described = request.mediaItem(details, voice.cover)
        if (player.currentMediaItem?.mediaMetadata != described.mediaMetadata) player.replaceMediaItem(player.currentMediaItemIndex, described)
    }

    private fun orderTracks() {
        player?.let { tracks = tracks.copy(inPlayOrder = it.tracksInPlayOrder(queue)) }
    }

    private fun mark(unreadable: Boolean) {
        val id = player?.currentMediaItem?.mediaId ?: return
        tracks = tracks.copy(unreadable = if (unreadable) tracks.unreadable + id else tracks.unreadable - id)
    }

    private fun publish() {
        val player = player ?: return
        val current = queue.firstOrNull { it.mediaId == player.currentMediaItem?.mediaId } ?: return
        _state.value = player.nowPlaying(queue, current, track?.fingerprint, details, voice, tracks)
    }

    private fun saveCurrent() {
        player?.let { save(it.currentPosition, it.duration) }
    }

    private fun save(positionMs: Long, durationMs: Long) {
        val track = track ?: return
        if (durationMs != C.TIME_UNSET) scope.launch { library.savePosition(track, positionMs, durationMs) }
    }

    private fun durationOf(index: Int): Long =
        player?.currentTimeline?.takeIf { index < it.windowCount }?.getWindow(index, Timeline.Window())?.durationMs ?: C.TIME_UNSET
}
