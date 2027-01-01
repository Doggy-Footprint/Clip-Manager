package com.doggy.clip_manager.feature.media_grid

import com.doggy.clip_manager.core.model.RecentPlayback
import kotlinx.serialization.Serializable

private const val BARELY_STARTED_MS = 5_000L
private const val NEARLY_OVER_MS = 5_000L

internal data class Played(val positionMs: Long, val lengthMs: Long, val atMs: Long) {
    val leftMs: Long get() = lengthMs - positionMs
    val finished: Boolean get() = leftMs <= NEARLY_OVER_MS
    val unfinished: Boolean get() = positionMs >= BARELY_STARTED_MS && !finished
    val fraction: Float get() = if (finished) 1f else positionMs.toFloat() / lengthMs
}

@Serializable
internal enum class WatchState { UNWATCHED, STARTED, FINISHED }

internal val Played?.watchState: WatchState
    get() = when {
        this == null -> WatchState.UNWATCHED
        finished -> WatchState.FINISHED
        unfinished -> WatchState.STARTED
        else -> WatchState.UNWATCHED
    }

internal fun List<MediaCard>.inPlayedOrder(descending: Boolean, played: Map<String, Played>): List<MediaCard> {
    val (watched, neverWatched) = partition { it.entry.uri in played }
    val oldestFirst = compareBy<MediaCard> { played[it.entry.uri]?.atMs }
    return watched.sortedWith(if (descending) oldestFirst.reversed() else oldestFirst) + neverWatched
}

internal data class ResumableCard(val card: MediaCard, val played: Played)

internal class PlaybackHistory(playbacks: List<RecentPlayback>) {
    private val oldestFirst = playbacks.sortedBy { it.playedAtMs }
    private val byPath = oldestFirst.associateBy { it.path }
    private val byFingerprint = oldestFirst.filter { it.fingerprint != null }.associateBy { it.fingerprint }

    fun of(card: MediaCard): Played? {
        val lengths = card.files.map { it.entry.durationMs ?: return null }
        val (index, last) = card.files
            .mapIndexedNotNull { index, file -> lastOf(file)?.let { index to it } }
            .maxByOrNull { (_, last) -> last.playedAtMs } ?: return null
        val total = lengths.sum()
        val position = (lengths.take(index).sum() + last.lastPositionMs).coerceAtMost(total)
        return if (total > 0 && position > 0) Played(position, total, last.playedAtMs) else null
    }

    private fun lastOf(file: CardFile): RecentPlayback? =
        listOfNotNull(byPath[file.entry.filePath], file.info?.let { byFingerprint[it.fingerprint] }).maxByOrNull { it.playedAtMs }
}

internal fun resumable(cards: List<MediaCard>, played: Map<String, Played>, hiddenAtMs: Long): ResumableCard? {
    val newest = cards.mapNotNull { card -> played[card.entry.uri]?.let { ResumableCard(card, it) } }.maxByOrNull { it.played.atMs }
    return newest?.takeIf { it.played.unfinished && it.played.atMs > hiddenAtMs }
}
