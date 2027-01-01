package com.doggy.clip_manager.feature.media_grid

import com.doggy.clip_manager.core.model.FileOperationSource

internal fun MediaCard.isIn(selected: Collection<FileOperationSource>): Boolean = sources.all { it in selected }

internal fun List<MediaCard>.sourcesUpTo(card: MediaCard, lastTouchedUri: String?, selected: Collection<FileOperationSource>): List<FileOperationSource> {
    val target = indexOfFirst { it.entry.uri == card.entry.uri }
    val lastTouched = indexOfFirst { shown -> shown.files.any { it.entry.uri == lastTouchedUri } && shown.isIn(selected) }
    if (target < 0 || lastTouched < 0) return card.sources
    return subList(minOf(target, lastTouched), maxOf(target, lastTouched) + 1).flatMap { it.sources }
}

internal fun List<MediaCard>.sourcesOutside(selected: Collection<FileOperationSource>): List<FileOperationSource> =
    filterNot { it.isIn(selected) }.flatMap { it.sources }
