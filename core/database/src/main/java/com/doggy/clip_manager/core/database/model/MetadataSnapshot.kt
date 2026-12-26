package com.doggy.clip_manager.core.database.model

import com.doggy.clip_manager.core.model.MediaKind

data class TaggedFiles(val tag: TagEntity, val fingerprints: List<String>)

data class ActorFiles(val actor: ActorEntity, val fingerprints: List<String>)

data class GroupedFiles(val kind: MediaKind, val fingerprints: List<String>)

data class MetadataSnapshot(
    val contents: List<FileContentEntity>,
    val favorites: List<FavoriteEntity>,
    val favoriteFolders: List<FavoriteFolderEntity>,
    val bookmarks: List<BookmarkEntity>,
    val tags: List<TaggedFiles>,
    val actors: List<ActorFiles>,
    val votes: List<VoteEntity>,
    val aliases: List<AliasEntity>,
    val covers: List<CoverEntity>,
    val groups: List<GroupedFiles>,
    val recents: List<RecentPlaybackEntity>,
    val archiveEntries: List<ArchiveEntryEntity>,
)
