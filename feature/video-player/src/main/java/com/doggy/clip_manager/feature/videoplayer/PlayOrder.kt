package com.doggy.clip_manager.feature.videoplayer

import com.doggy.clip_manager.core.extension.OpenRequest
import kotlin.random.Random

internal data class PlayOrder(
    val items: List<OpenRequest> = emptyList(),
    val position: Int = -1,
    val shuffled: Boolean = false,
) {
    val current: OpenRequest? get() = items.getOrNull(position)

    val hasPrevious: Boolean get() = position > 0

    val hasNextInRound: Boolean get() = position in 0 until items.lastIndex

    val hasNext: Boolean get() = hasNextInRound || (shuffled && items.size > 1)

    fun previous(): PlayOrder? = if (hasPrevious) copy(position = position - 1) else null

    fun next(random: Random): PlayOrder? = when {
        hasNextInRound -> copy(position = position + 1)
        shuffled -> anotherRound(random)
        else -> null
    }

    fun anotherRound(random: Random): PlayOrder? = when {
        items.size < 2 -> null
        shuffled -> shuffle(items, items[position], random).copy(position = 1)
        else -> copy(position = 0)
    }

    fun isShuffleOf(items: List<OpenRequest>, current: OpenRequest): Boolean =
        shuffled && this.current == current && this.items.size == items.size && this.items.toSet() == items.toSet()

    fun replacing(from: OpenRequest, to: OpenRequest): PlayOrder = copy(items = items.replacing(from, to))

    companion object {
        fun listed(items: List<OpenRequest>, current: OpenRequest) = PlayOrder(items, items.indexOf(current))

        fun shuffle(items: List<OpenRequest>, current: OpenRequest, random: Random) =
            PlayOrder(listOf(current) + (items - current).shuffled(random), position = 0, shuffled = true)
    }
}

internal fun List<OpenRequest>.replacing(from: OpenRequest, to: OpenRequest): List<OpenRequest> = map { if (it == from) to else it }

internal fun List<OpenRequest>.withGroupsTogether(filesOf: (OpenRequest) -> List<OpenRequest>?): List<OpenRequest> =
    flatMap { filesOf(it) ?: listOf(it) }.distinct()

internal fun List<OpenRequest>.oncePerGroup(filesOf: (OpenRequest) -> List<OpenRequest>?): List<OpenRequest> =
    map { filesOf(it)?.first() ?: it }.distinct()
