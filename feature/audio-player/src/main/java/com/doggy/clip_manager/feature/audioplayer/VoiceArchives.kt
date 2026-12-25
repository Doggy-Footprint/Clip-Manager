package com.doggy.clip_manager.feature.audioplayer

import android.graphics.Bitmap
import com.doggy.clip_manager.core.data.operation.ArchiveEntry
import com.doggy.clip_manager.core.data.operation.ArchiveException
import com.doggy.clip_manager.core.data.operation.ArchiveFailure
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.model.FileOperationSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

internal const val MAX_WORK_FOLDERS = 200
internal const val MAX_SUBTITLE_BYTES = 2 * 1024 * 1024
private const val COVER_MAX_PX = 256
private const val COVER_QUALITY = 85

internal data class TrackVoice(
    val subtitles: List<Subtitle> = emptyList(),
    val subtitle: Subtitle? = null,
    val lines: List<SubtitleLine> = emptyList(),
    val pictures: List<FileOperationSource> = emptyList(),
    val cover: ByteArray? = null,
)

@Singleton
internal class VoiceArchives @Inject constructor(
    private val archives: ArchiveRepository,
    private val sources: SourceReader,
    private val covers: TrackCovers,
) {
    suspend fun holdsAudio(zip: File): Boolean = withContext(Dispatchers.IO) {
        filesIn(zip, password = null).firstOrNull { isAudio(it.path) } != null
    }

    suspend fun work(source: FileOperationSource): VoiceWork = readWork(sources.localFile(source), password = null)

    fun observeVoice(track: FileOperationSource, choice: Flow<Subtitle?>): Flow<TrackVoice> = flow {
        if (track !is FileOperationSource.Archived) return@flow
        val work = workHolding(track) ?: return@flow
        val subtitles = work.subtitlesOf(track.path.trim('/'))
        val lines = choice.map { subtitles.following(it) }.distinctUntilChanged().map { subtitle ->
            TrackVoice(subtitles, subtitle, subtitle?.let { linesOf(work.archived(it.path)) }.orEmpty(), work.pictures)
        }
        val cover = flow {
            emit(null)
            work.pictures.firstOrNull()?.let { emit(covers.bitmap(it, COVER_MAX_PX)?.jpeg()) }
        }
        emitAll(combine(lines, cover) { voice, jpeg -> voice.copy(cover = jpeg) })
    }.flowOn(Dispatchers.Default)

    private suspend fun workHolding(track: FileOperationSource.Archived): VoiceWork? = try {
        readWork(track.archive, track.password)
    } catch (_: ArchiveException) {
        null
    } catch (_: IOException) {
        null
    }

    private suspend fun readWork(zip: File, password: CharArray?): VoiceWork {
        val files = filesIn(zip, password).toList()
        return VoiceWork(zip, files.filterNot { isSubtitle(it.path) && it.size > MAX_SUBTITLE_BYTES }.map { it.path }, password)
    }

    private fun filesIn(zip: File, password: CharArray?): Flow<ArchiveEntry> = flow {
        requireSmallDirectory(zip)
        val folders = ArrayDeque(listOf(""))
        repeat(MAX_WORK_FOLDERS) {
            val folder = folders.removeFirstOrNull() ?: return@flow
            val listing = archives.list(zip, folder, password)
            listing.failureReason?.takeIf { it != ArchiveFailure.UNSAFE_ENTRY }?.let { throw ArchiveException(it) }
            for (entry in listing.entries.filterNot { it.isSystemFile() }) {
                if (entry.isDirectory) folders += entry.path else emit(entry)
            }
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun linesOf(subtitle: FileOperationSource.Archived): List<SubtitleLine> = try {
        val bytes = archives.open(subtitle.archive, subtitle.path, subtitle.password)
        if (bytes.size > MAX_SUBTITLE_BYTES) emptyList() else parseSubtitle(decodeSubtitle(bytes))
    } catch (_: ArchiveException) {
        emptyList()
    }
}

private fun ArchiveEntry.isSystemFile() = path.fileName.let { it.startsWith(".") || it == "__MACOSX" }

private fun List<Subtitle>.following(choice: Subtitle?): Subtitle? =
    firstOrNull { it.path == choice?.path } ?: choice?.let { chosen -> firstOrNull { it.language == chosen.language } } ?: firstOrNull()

private fun Bitmap.jpeg(): ByteArray = ByteArrayOutputStream().also { compress(Bitmap.CompressFormat.JPEG, COVER_QUALITY, it) }.toByteArray()
