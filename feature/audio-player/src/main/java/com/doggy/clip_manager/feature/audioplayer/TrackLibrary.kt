package com.doggy.clip_manager.feature.audioplayer

import com.doggy.clip_manager.core.data.operation.ArchiveException
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.data.repository.FileInfoRepository
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.data.repository.MediaMetadataRepository
import com.doggy.clip_manager.core.data.repository.RecentPlaybackRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.RecentPlayback
import com.doggy.clip_manager.core.model.archiveEntryKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private const val FINISHED_WITHIN_MS = 3_000L

internal data class TrackFavorite(val fingerprint: String, val favorite: Boolean)

internal data class Track(val path: String, val fingerprint: String?)

internal fun resumePositionMs(positionMs: Long, durationMs: Long): Long =
    if (positionMs >= durationMs - FINISHED_WITHIN_MS) 0L else positionMs

@Singleton
internal class TrackLibrary @Inject constructor(
    private val identities: MediaIdentityRepository,
    private val archives: ArchiveRepository,
    private val sources: SourceReader,
    private val recents: RecentPlaybackRepository,
    private val fileInfo: FileInfoRepository,
    private val metadata: MediaMetadataRepository,
    private val covers: TrackCovers,
) {
    private val positions = Mutex()

    suspend fun identify(source: FileOperationSource): Track? = when (source) {
        is FileOperationSource.Local -> source.file.absolutePath.let { Track(it, identities.resolve(it)) }
        is FileOperationSource.Content -> Track(source.uri, null)
        is FileOperationSource.Archived -> keyOf(source)?.let { key ->
            if (!sources.isCopy(source.archive)) fileInfo.rememberInArchive(source, key)
            Track(key, key)
        }
    }

    suspend fun savedPosition(track: Track): Long =
        positions.withLock { recents.latest(track.path, track.fingerprint)?.lastPositionMs ?: 0L }

    suspend fun savePosition(track: Track, positionMs: Long, durationMs: Long) = positions.withLock {
        recents.record(RecentPlayback(track.path, resumePositionMs(positionMs, durationMs), System.currentTimeMillis(), track.fingerprint))
    }

    fun observeDetails(fingerprint: String?): Flow<TrackDetails> {
        if (fingerprint == null) return flowOf(TrackDetails())
        val named = fileInfo.observe(fingerprint).map { Triple(it.alias, it.coverPath, it.favorite) }.distinctUntilChanged()
            .map { (alias, coverPath, favorite) -> TrackDetails(alias, covers.imagesOf(coverPath), hasCover = coverPath != null, favorite = favorite) }
        return combine(named, metadata.observeBookmarks(fingerprint)) { details, bookmarks -> details.copy(bookmarks = bookmarks) }
    }

    fun observeFavorite(source: FileOperationSource): Flow<TrackFavorite?> = flow {
        val fingerprint = identify(source)?.fingerprint
        if (fingerprint == null) emit(null) else emitAll(fileInfo.observe(fingerprint).map { TrackFavorite(fingerprint, it.favorite) })
    }

    suspend fun setFavorite(fingerprint: String, favorite: Boolean) = fileInfo.setFavorite(listOf(fingerprint), MediaKind.AUDIO, favorite)

    suspend fun addBookmark(fingerprint: String, positionMs: Long) {
        metadata.addBookmark(fingerprint, MediaKind.AUDIO, positionMs)
    }

    suspend fun removeBookmark(id: Long) = metadata.removeBookmark(id)

    suspend fun renameBookmark(id: Long, note: String) = fileInfo.renameBookmark(id, note)

    private suspend fun keyOf(source: FileOperationSource.Archived): String? = try {
        val path = source.path.trim('/')
        val folder = archives.list(source.archive, path.substringBeforeLast('/', ""), source.password)
        folder.entries.firstOrNull { it.path == path }?.let { entry ->
            (entry.crc ?: archives.checksum(source.archive, source.path, source.password))?.let { archiveEntryKey(it, entry.size) }
        }
    } catch (_: ArchiveException) {
        null
    } catch (_: IOException) {
        null
    }
}
