package com.doggy.clip_manager.core.data.repository

import com.doggy.clip_manager.core.database.dao.BookmarkDao
import com.doggy.clip_manager.core.database.dao.FavoriteDao
import com.doggy.clip_manager.core.database.dao.FileInfoDao
import com.doggy.clip_manager.core.database.model.AliasEntity
import com.doggy.clip_manager.core.database.model.CoverEntity
import com.doggy.clip_manager.core.database.model.FavoriteEntity
import com.doggy.clip_manager.core.database.model.FavoriteFolderEntity
import com.doggy.clip_manager.core.database.model.asExternalModel
import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.FileStamp
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.VoteSide
import com.doggy.clip_manager.core.model.VoteStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject

interface FileInfoRepository {
    fun observeByPath(): Flow<Map<String, FileInfo>>

    fun observe(fingerprint: String): Flow<FileInfo>

    fun observeFavoritesInArchives(): Flow<Map<FileOperationSource.Archived, FileInfo>>

    suspend fun rememberInArchive(entry: FileOperationSource.Archived, fingerprint: String)

    suspend fun reconcile(files: Collection<FileStamp>)

    suspend fun setFavorite(fingerprints: Collection<String>, kind: MediaKind, favorite: Boolean)

    fun observeFavoriteFolders(): Flow<Set<String>>

    suspend fun setFavoriteFolder(path: String, favorite: Boolean)

    suspend fun vote(fingerprints: Collection<String>, side: VoteSide, step: VoteStep)

    suspend fun setAlias(fingerprint: String, name: String)

    suspend fun setCover(fingerprint: String, path: String?)

    suspend fun renameBookmark(id: Long, name: String)
}

internal class OfflineFileInfoRepository @Inject constructor(
    private val dao: FileInfoDao,
    private val favorites: FavoriteDao,
    private val bookmarks: BookmarkDao,
    private val identities: OfflineMediaIdentityRepository,
) : FileInfoRepository {
    override fun observeByPath(): Flow<Map<String, FileInfo>> =
        dao.observeByPath().map { rows -> rows.associate { it.path to it.info.asExternalModel() } }.flowOn(Dispatchers.Default)

    override fun observe(fingerprint: String): Flow<FileInfo> = dao.observe(fingerprint).map { it.asExternalModel() }

    override fun observeFavoritesInArchives(): Flow<Map<FileOperationSource.Archived, FileInfo>> = dao.observeFavoritesInArchives()
        .map { rows -> rows.associate { FileOperationSource.Archived(File(it.archivePath), it.entryPath) to it.info.asExternalModel() } }
        .flowOn(Dispatchers.Default)

    override suspend fun rememberInArchive(entry: FileOperationSource.Archived, fingerprint: String) {
        val archive = identities.resolve(entry.archive.absolutePath) ?: return
        dao.rememberInArchive(archive, entry.path.trim('/'), fingerprint)
    }

    override suspend fun reconcile(files: Collection<FileStamp>) = identities.reconcile(files)

    override suspend fun setFavorite(fingerprints: Collection<String>, kind: MediaKind, favorite: Boolean) {
        val rows = fingerprints.map { FavoriteEntity(it, kind.name) }
        if (favorite) favorites.insert(rows) else favorites.delete(rows)
    }

    override fun observeFavoriteFolders(): Flow<Set<String>> = favorites.observeFolders().map { it.toSet() }

    override suspend fun setFavoriteFolder(path: String, favorite: Boolean) {
        val folder = FavoriteFolderEntity(path)
        if (favorite) favorites.insertFolder(folder) else favorites.deleteFolder(folder)
    }

    override suspend fun vote(fingerprints: Collection<String>, side: VoteSide, step: VoteStep) = dao.vote(fingerprints, side, step.delta)

    override suspend fun setAlias(fingerprint: String, name: String) =
        if (name.isBlank()) dao.clearAlias(fingerprint) else dao.setAlias(AliasEntity(fingerprint, name))

    override suspend fun setCover(fingerprint: String, path: String?) =
        if (path == null) dao.clearCover(fingerprint) else dao.setCover(CoverEntity(fingerprint, path))

    override suspend fun renameBookmark(id: Long, name: String) = bookmarks.rename(id, name.takeUnless { it.isBlank() })
}
