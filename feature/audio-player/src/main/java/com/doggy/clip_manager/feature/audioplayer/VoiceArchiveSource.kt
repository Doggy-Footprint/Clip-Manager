package com.doggy.clip_manager.feature.audioplayer

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import com.doggy.clip_manager.core.data.media.MediaSource
import com.doggy.clip_manager.core.data.operation.ArchiveException
import com.doggy.clip_manager.core.data.operation.ArchiveFailure
import com.doggy.clip_manager.core.data.settings.AppSettingsRepository
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MediaQuery
import com.doggy.clip_manager.core.model.ViewerKind
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class ReadZip(val sizeBytes: Long, val modifiedMs: Long, val holdsAudio: Boolean, val damaged: Boolean = false)

@Singleton
internal class VoiceArchiveSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: AppSettingsRepository,
    private val voices: VoiceArchives,
) : MediaSource {
    private val scanning = Mutex()
    private val memory by lazy { AtomicFile(File(context.cacheDir, "voice_archives.json")) }
    private var remembered: Map<String, ReadZip>? = null

    override suspend fun query(query: MediaQuery): List<MediaEntry> {
        if (MediaKind.AUDIO !in query.kinds) return emptyList()
        val folders = settings.voiceFolders.first()
        return withContext(Dispatchers.IO) { scanning.withLock { zipsBelow(folders).filter { it.value.holdsAudio }.map { entryOf(it.key, it.value) } } }
    }

    private suspend fun zipsBelow(folders: List<String>): Map<File, ReadZip> {
        val before = remembered ?: recall()
        val found = linkedMapOf<File, ReadZip>()
        var finished = false
        try {
            for (zip in folders.asSequence().flatMap { zipsIn(File(it)) }.distinct()) {
                currentCoroutineContext().ensureActive()
                found[zip] = read(zip, before[zip.path]) ?: continue
            }
            finished = true
        } finally {
            val seen = found.mapKeys { it.key.path }
            val kept = if (finished) seen else before + seen
            remembered = kept
            if (kept != before) keep(kept)
        }
        return found
    }

    private suspend fun read(zip: File, before: ReadZip?): ReadZip? {
        val sizeBytes = zip.length()
        val modifiedMs = zip.lastModified()
        if (before != null && before.sizeBytes == sizeBytes && before.modifiedMs == modifiedMs) return before
        return try {
            ReadZip(sizeBytes, modifiedMs, holdsAudio = voices.holdsAudio(zip))
        } catch (e: ArchiveException) {
            ReadZip(sizeBytes, modifiedMs, holdsAudio = false, damaged = e.failure == ArchiveFailure.CORRUPT)
        } catch (_: IOException) {
            null
        }
    }

    private fun recall(): Map<String, ReadZip> = try {
        Json.decodeFromString(memory.readFully().decodeToString())
    } catch (_: IOException) {
        emptyMap()
    } catch (_: SerializationException) {
        emptyMap()
    }

    private fun keep(zips: Map<String, ReadZip>) {
        val written = try {
            memory.startWrite()
        } catch (_: IOException) {
            return
        }
        try {
            written.write(Json.encodeToString(zips.filterValues { !it.damaged }).encodeToByteArray())
            memory.finishWrite(written)
        } catch (_: IOException) {
            memory.failWrite(written)
        }
    }
}

private fun zipsIn(folder: File): Sequence<File> = folder.walkTopDown()
    .onEnter { it == folder || !it.name.startsWith(".") }
    .filter { it.extension.equals("zip", ignoreCase = true) && !it.name.startsWith(".") && it.isFile }

private fun entryOf(zip: File, read: ReadZip) = MediaEntry(
    uri = Uri.fromFile(zip).toString(),
    filePath = zip.path,
    displayName = zip.name,
    kind = MediaKind.AUDIO,
    bucketName = zip.parentFile?.name,
    dateModifiedSeconds = read.modifiedMs / 1_000,
    durationMs = null,
    sizeBytes = read.sizeBytes,
    opensAs = ViewerKind.AUDIO,
)
