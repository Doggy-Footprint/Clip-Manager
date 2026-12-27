package com.doggy.clip_manager.core.testing.repository

import com.doggy.clip_manager.core.model.Actor
import com.doggy.clip_manager.core.model.Bookmark
import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MergeGroup
import com.doggy.clip_manager.core.model.Tag
import com.doggy.clip_manager.core.model.Votes
import com.doggy.clip_manager.core.model.matchKeyOf
import kotlinx.coroutines.flow.MutableStateFlow

internal data class LabelLink(val fingerprint: String, val labelId: Long)

internal data class StoredMetadata(
    val fingerprints: Map<String, String> = emptyMap(),
    val favorites: Map<String, MediaKind> = emptyMap(),
    val favoriteFolders: Set<String> = emptySet(),
    val bookmarks: List<Bookmark> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val tagLinks: Set<LabelLink> = emptySet(),
    val actors: List<Actor> = emptyList(),
    val actorLinks: Set<LabelLink> = emptySet(),
    val votes: Map<String, Votes> = emptyMap(),
    val aliases: Map<String, String> = emptyMap(),
    val covers: Map<String, String> = emptyMap(),
    val groups: List<MergeGroup> = emptyList(),
    val archived: Map<FileOperationSource.Archived, String> = emptyMap(),
) {
    fun infoOf(fingerprint: String) = FileInfo(
        fingerprint = fingerprint,
        favorite = fingerprint in favorites,
        alias = aliases[fingerprint],
        votes = votes[fingerprint] ?: Votes(),
        tags = tags.filter { LabelLink(fingerprint, it.id) in tagLinks }
            .sortedWith(compareByDescending<Tag> { it.starred }.thenBy { matchKeyOf(it.name) }.thenBy { it.gender }),
        actors = actors.filter { LabelLink(fingerprint, it.id) in actorLinks }.sortedBy { matchKeyOf(it.name) },
        coverPath = covers[fingerprint],
        groupId = groups.firstOrNull { fingerprint in it.fingerprints }?.id,
    )
}

class TestMetadataStore {
    internal val state = MutableStateFlow(StoredMetadata())
    private var lastId = 0L

    internal fun newId(): Long = ++lastId

    fun identify(path: String, fingerprint: String?) = change {
        copy(fingerprints = if (fingerprint == null) fingerprints - path else fingerprints + (path to fingerprint))
    }

    internal fun change(edit: StoredMetadata.() -> StoredMetadata) {
        state.value = state.value.edit()
    }
}

internal fun movedPath(path: String, from: String, to: String): String =
    if (path == from || path.startsWith("$from/")) to + path.removePrefix(from) else path

internal fun Set<LabelLink>.merging(from: Long, into: Long): Set<LabelLink> =
    mapTo(mutableSetOf()) { if (it.labelId == from) it.copy(labelId = into) else it }

internal fun linksOf(fingerprints: Collection<String>, ids: Collection<Long>): Set<LabelLink> =
    fingerprints.flatMapTo(mutableSetOf()) { fingerprint -> ids.map { LabelLink(fingerprint, it) } }
