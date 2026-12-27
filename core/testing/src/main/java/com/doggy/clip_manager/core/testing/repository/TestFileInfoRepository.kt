package com.doggy.clip_manager.core.testing.repository

import com.doggy.clip_manager.core.data.repository.FileInfoRepository
import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.FileStamp
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.VoteSide
import com.doggy.clip_manager.core.model.VoteStep
import com.doggy.clip_manager.core.model.Votes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class TestFileInfoRepository(private val store: TestMetadataStore = TestMetadataStore()) : FileInfoRepository {
    val reconciled = mutableListOf<Collection<FileStamp>>()

    override fun observeByPath(): Flow<Map<String, FileInfo>> =
        store.state.map { state -> state.fingerprints.mapValues { state.infoOf(it.value) } }

    override fun observe(fingerprint: String): Flow<FileInfo> = store.state.map { it.infoOf(fingerprint) }

    override fun observeFavoritesInArchives(): Flow<Map<FileOperationSource.Archived, FileInfo>> =
        store.state.map { state -> state.archived.filterValues { it in state.favorites }.mapValues { state.infoOf(it.value) } }

    override suspend fun rememberInArchive(entry: FileOperationSource.Archived, fingerprint: String) = store.change {
        copy(archived = archived + (FileOperationSource.Archived(entry.archive, entry.path.trim('/')) to fingerprint))
    }

    override suspend fun reconcile(files: Collection<FileStamp>) {
        reconciled += files
    }

    override suspend fun setFavorite(fingerprints: Collection<String>, kind: MediaKind, favorite: Boolean) = store.change {
        copy(favorites = if (favorite) fingerprints.associateWith { kind } + favorites else favorites - fingerprints.toSet())
    }

    override fun observeFavoriteFolders(): Flow<Set<String>> = store.state.map { it.favoriteFolders }

    override suspend fun setFavoriteFolder(path: String, favorite: Boolean) = store.change {
        copy(favoriteFolders = if (favorite) favoriteFolders + path else favoriteFolders - path)
    }

    override suspend fun vote(fingerprints: Collection<String>, side: VoteSide, step: VoteStep) = store.change {
        copy(votes = votes + fingerprints.associateWith { (votes[it] ?: Votes()).stepped(side, step) })
    }

    private fun Votes.stepped(side: VoteSide, step: VoteStep): Votes = when (side) {
        VoteSide.LIKE -> copy(likes = maxOf(0, likes + step.delta))
        VoteSide.DISLIKE -> copy(dislikes = maxOf(0, dislikes + step.delta))
    }

    override suspend fun setAlias(fingerprint: String, name: String) = store.change {
        copy(aliases = if (name.isBlank()) aliases - fingerprint else aliases + (fingerprint to name))
    }

    override suspend fun setCover(fingerprint: String, path: String?) = store.change {
        copy(covers = if (path == null) covers - fingerprint else covers + (fingerprint to path))
    }

    override suspend fun renameBookmark(id: Long, name: String) = store.change {
        copy(bookmarks = bookmarks.map { if (it.id == id) it.copy(name = name.takeUnless(String::isBlank)) else it })
    }
}
