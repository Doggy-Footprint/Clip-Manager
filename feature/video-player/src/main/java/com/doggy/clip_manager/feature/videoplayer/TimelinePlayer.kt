package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.doggy.clip_manager.core.extension.ClipRange
import com.doggy.clip_manager.feature.videoplayer.engine.NativePlayer
import com.doggy.clip_manager.feature.videoplayer.engine.SeekMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val POSITION_POLL_MS = 200L
private const val SHORTEST_POLL_MS = 10L
private const val OPEN_AHEAD_MS = 10_000L

internal data class FilePlace(val file: TimelineFile, val positionMs: Long)

internal class TimelinePlayer(
    private val scope: CoroutineScope,
    private val speed: () -> Float,
    private val sound: SoundFocus,
    private val onFileLeft: (FilePlace) -> Unit,
    private val onFileEntered: () -> Unit,
) {
    var timeline: Timeline by mutableStateOf(Timeline())
        private set
    var fileIndex: Int by mutableIntStateOf(0)
        private set
    var player: NativePlayer by mutableStateOf(NativePlayer())
        private set
    var opened: Boolean by mutableStateOf(false)
        private set
    var isPlaying: Boolean by mutableStateOf(false)
        private set
    var soundRefused: Boolean by mutableStateOf(false)
        private set
    var positionMs: Long by mutableLongStateOf(0L)
        private set
    var abRepeat: AbRepeat by mutableStateOf(AbRepeat.Off)
        private set
    val display = VideoDisplay(scope)
    private val ahead = FileAhead(scope)
    private var heading: Heading? = null
    private var switching: Job? = null

    private data class Heading(val target: FilePosition, val mode: SeekMode)

    private data class Jump(val atMs: Long, val target: FilePosition)

    init {
        sound.onEvent = { event ->
            when (event) {
                SoundEvent.LOST -> pause()
                SoundEvent.LOST_FOR_NOW -> fallSilent()
                SoundEvent.REGAINED -> play()
            }
        }
    }

    val file: TimelineFile? get() = timeline.files.getOrNull(fileIndex)

    private val isAtEnd: Boolean get() = heading == null && fileIndex == timeline.files.lastIndex && player.isEnded()

    fun shownFrame(): FilePlace? = file?.let { FilePlace(it, player.positionMs()) }

    fun destination(): FilePlace? = heading?.target?.let { FilePlace(timeline.files[it.file], it.positionMs) } ?: shownFrame()

    fun clipInShownFile(): ClipRange? {
        val range = abRepeat as? AbRepeat.Range ?: return null
        val clip = timeline.rangeWithin(fileIndex, range.aMs, range.bMs) ?: return null
        return ClipRange(clip.first * 1_000L, clip.last * 1_000L)
    }

    fun open(path: String) {
        close()
        val next = NativePlayer()
        val ok = next.open(path)
        timeline = Timeline(listOf(TimelineFile(path, next.durationMs())))
        show(next, ok)
    }

    fun close() {
        heading = null
        switching?.cancel()
        ahead.drop()
        display.clear()
        player.release()
        isPlaying = false
        sound.release()
        soundRefused = false
        timeline = Timeline()
        fileIndex = 0
        positionMs = 0L
        abRepeat = AbRepeat.Off
    }

    fun identify(fingerprint: String?) {
        timeline = timeline.copy(files = timeline.files.map { it.copy(fingerprint = fingerprint) })
    }

    fun rename(from: String, to: String) {
        timeline = timeline.copy(files = timeline.files.map { if (it.path == from) it.copy(path = to) else it })
    }

    fun rearrange(next: Timeline): Boolean {
        val index = next.files.indexOfFirst { it.fingerprint == file?.fingerprint }
        if (index < 0 || next == timeline) return false
        val moved = !next.hasSameSpansAs(timeline)
        timeline = next
        fileIndex = index
        if (moved) {
            switching?.cancel()
            ahead.drop()
            abRepeat = AbRepeat.Off
            stay()
        }
        return moved
    }

    fun play() {
        if (!mayPlay(player)) return
        if (heading != null) {
            isPlaying = true
            return
        }
        player.play()
        isPlaying = player.isPlaying()
    }

    fun pause() {
        fallSilent()
        sound.release()
    }

    fun consumeSoundRefusal() {
        soundRefused = false
    }

    fun togglePlayback() {
        if (isPlaying) return pause()
        if (isAtEnd) seekTo(abRepeat.pointB?.let { abRepeat.pointA } ?: 0L, SeekMode.EXACT)
        play()
    }

    fun currentMs(): Long = when {
        file == null -> 0L
        else -> timeline.groupPosition(heading?.target ?: FilePosition(fileIndex, player.positionMs()))
    }

    fun refreshPosition() {
        positionMs = currentMs()
    }

    fun previewPosition(positionMs: Long) {
        this.positionMs = positionMs
    }

    fun seekTo(positionMs: Long, mode: SeekMode) {
        this.positionMs = positionMs
        val target = timeline.locate(positionMs)
        if (target.file != fileIndex) return headFor(target, mode)
        player.seekTo(target.positionMs, mode)
        if (heading != null) stay()
    }

    fun setSpeed(value: Float) = player.setSpeed(value)

    fun openAbRepeat() {
        if (abRepeat == AbRepeat.Off) abRepeat = AbRepeat.Unmarked
    }

    fun clearAbRepeat() {
        abRepeat = AbRepeat.Off
    }

    fun markA() {
        abRepeat = abRepeat.markA(currentMs())
    }

    fun markB() {
        abRepeat = abRepeat.markB(currentMs())
    }

    fun reachedEnd(): Boolean {
        if (heading != null) return false
        refreshPosition()
        val range = abRepeat as? AbRepeat.Range
        when {
            range != null && (positionMs >= range.bMs || isAtEnd) -> seekTo(range.aMs, SeekMode.EXACT)
            isAtEnd -> return true
            player.isEnded() -> headFor(FilePosition(fileIndex + 1, 0L), SeekMode.EXACT)
            else -> openAhead()
        }
        return false
    }

    fun untilNextCheckMs(): Long = if (nextJump()?.isWithin(POSITION_POLL_MS) == true) SHORTEST_POLL_MS else POSITION_POLL_MS

    private fun mayPlay(next: NativePlayer): Boolean {
        val allowed = next.audioTrack() == null || sound.claim()
        soundRefused = !allowed
        return allowed
    }

    private fun fallSilent() {
        player.pause()
        isPlaying = false
    }

    private fun nextJump(): Jump? {
        if (file == null) return null
        val fileEndMs = timeline.startOf(fileIndex + 1)
        val isLastFile = fileIndex == timeline.files.lastIndex
        val range = abRepeat as? AbRepeat.Range
        return when {
            range != null && (isLastFile || range.bMs <= fileEndMs) -> Jump(range.bMs, timeline.locate(range.aMs))
            isLastFile -> null
            else -> Jump(fileEndMs, FilePosition(fileIndex + 1, 0L))
        }
    }

    private fun Jump.isWithin(wallMs: Long): Boolean = atMs - positionMs <= wallMs * speed()

    private fun openAhead() {
        if (switching?.isActive == true) return
        val next = nextJump()?.takeIf { it.target.file != fileIndex && it.isWithin(OPEN_AHEAD_MS) }
        if (next == null) ahead.drop() else ahead.prepare(timeline.files[next.target.file].path)
    }

    private fun stay() {
        heading = null
        refreshPosition()
        if (isPlaying) player.play()
    }

    private fun headFor(target: FilePosition, mode: SeekMode) {
        heading = Heading(target, mode)
        player.pause()
        if (switching?.isActive == true) return
        switching = scope.launch {
            while (true) {
                val wanted = heading?.target?.file ?: break
                val path = timeline.files[wanted].path
                enter(wanted, ahead.take(path) ?: openPlayer(path))
            }
        }
    }

    private fun enter(index: Int, next: NativePlayer?) {
        val arrival = heading?.takeIf { it.target.file == index }
        if (arrival == null) {
            next?.release()
            return
        }
        if (next == null) return skip(index)
        shownFrame()?.let(onFileLeft)
        next.inheritDecoderChoice(player)
        player.release()
        heading = null
        fileIndex = index
        next.seekTo(arrival.target.positionMs, arrival.mode)
        show(next, ok = true)
        refreshPosition()
        isPlaying = isPlaying && mayPlay(next)
        if (isPlaying) next.play()
        onFileEntered()
    }

    private fun skip(index: Int) {
        timeline = Timeline(timeline.files.filterIndexed { i, _ -> i != index })
        if (index < fileIndex) fileIndex--
        abRepeat = AbRepeat.Off
        stay()
    }

    private fun show(next: NativePlayer, ok: Boolean) {
        player = next
        opened = ok
        if (ok) next.setSpeed(speed())
        display.show(next)
    }
}
