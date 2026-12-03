package com.doggy.clip_manager.feature.audioplayer

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import kotlin.random.Random

internal enum class RepeatMode {
    OFF,
    ALL,
    ONE,
    ;

    fun next(): RepeatMode = entries[(ordinal + 1) % entries.size]
}

internal enum class TrackEnd { STOP, REPLAY, NEXT, FIRST, RESHUFFLE }

internal fun trackEnd(repeat: RepeatMode, shuffle: Boolean, hasNext: Boolean): TrackEnd = when {
    repeat == RepeatMode.ONE -> TrackEnd.REPLAY
    hasNext -> TrackEnd.NEXT
    repeat == RepeatMode.OFF -> TrackEnd.STOP
    shuffle -> TrackEnd.RESHUFFLE
    else -> TrackEnd.FIRST
}

@Stable
internal class PlayQueue(private val random: Random = Random.Default) {
    var repeat: RepeatMode by mutableStateOf(RepeatMode.OFF)
        private set
    private var shuffled: List<OpenRequest>? by mutableStateOf(null)

    val shuffle: Boolean get() = shuffled != null

    fun cycleRepeat() {
        repeat = repeat.next()
    }

    fun toggleShuffle(navigator: ExtensionNavigator, current: OpenRequest) {
        shuffled = if (shuffle) null else shuffledFrom(navigator, current)
    }

    fun follow(navigator: ExtensionNavigator, current: OpenRequest) {
        val order = shuffled ?: return
        if (current !in order) shuffled = shuffledFrom(navigator, current)
    }

    fun neighbor(navigator: ExtensionNavigator, current: OpenRequest, step: Int): OpenRequest? {
        val order = shuffled
        return if (order != null && current in order) order.getOrNull(order.indexOf(current) + step) else navigator.adjacent(current, step)
    }

    fun step(navigator: ExtensionNavigator, current: OpenRequest, step: Int) {
        neighbor(navigator, current, step)?.let { navigator.openInQueue(current, it) }
    }

    fun onTrackEnd(navigator: ExtensionNavigator, current: OpenRequest, replay: () -> Unit) {
        val next = neighbor(navigator, current, 1)
        when (trackEnd(repeat, shuffle, next != null)) {
            TrackEnd.STOP -> Unit
            TrackEnd.REPLAY -> replay()
            TrackEnd.NEXT -> next?.let { navigator.openInQueue(current, it) }
            TrackEnd.FIRST -> open(navigator, current, navigator.queueAround(current).first(), replay)
            TrackEnd.RESHUFFLE -> {
                val order = (navigator.queueAround(current) - current).shuffled(random) + current
                shuffled = order
                open(navigator, current, order.first(), replay)
            }
        }
    }

    private fun shuffledFrom(navigator: ExtensionNavigator, current: OpenRequest): List<OpenRequest> =
        listOf(current) + (navigator.queueAround(current) - current).shuffled(random)

    private fun open(navigator: ExtensionNavigator, current: OpenRequest, target: OpenRequest, replay: () -> Unit) {
        if (target == current) replay() else navigator.openInQueue(current, target)
    }
}

internal fun ExtensionNavigator.queueAround(request: OpenRequest): List<OpenRequest> {
    fun walk(direction: Int) = generateSequence(1) { it + 1 }
        .map { adjacent(request, it * direction) }
        .takeWhile { it != null }
        .filterNotNull()
        .toList()
    return walk(-1).asReversed() + request + walk(1)
}

private fun ExtensionNavigator.openInQueue(current: OpenRequest, target: OpenRequest) {
    val queue = queueAround(current)
    openAdjacent(current, queue.indexOf(target) - queue.indexOf(current))
}
