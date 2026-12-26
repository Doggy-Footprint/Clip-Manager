package com.doggy.clip_manager.feature.videoplayer.export

import com.doggy.clip_manager.core.data.NaturalOrder
import com.doggy.clip_manager.feature.videoplayer.engine.ExportMonitor
import com.doggy.clip_manager.feature.videoplayer.engine.ExportStatus
import com.doggy.clip_manager.feature.videoplayer.engine.GifClip
import com.doggy.clip_manager.feature.videoplayer.engine.MediaExporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private const val GIF_FILE_MAX_SIDE = 480
private const val PROGRESS_STEPS = 100

private val FOLDER_SOUND_EXTENSIONS = setOf("wav", "mp4")

internal enum class ExportFormat(val extension: String) { GIF("gif"), MP3("mp3") }

internal data class ExportRequest(val format: ExportFormat, val sources: List<File>, val audioStream: Int? = null)

internal data class ExportProgress(
    val format: ExportFormat,
    val name: String? = null,
    val done: Int = 0,
    val total: Int = 0,
    val fraction: Float = 0f,
)

internal data class ExportSummary(
    val format: ExportFormat,
    val saved: List<File> = emptyList(),
    val skipped: Int = 0,
    val failures: List<ExportStatus> = emptyList(),
    val cancelled: Boolean = false,
)

internal fun soundFilesIn(folder: File): List<File> = folder.listFiles().orEmpty()
    .filter { it.extension.lowercase() in FOLDER_SOUND_EXTENSIONS && !it.name.startsWith('.') && it.isFile }
    .sortedWith(compareBy(NaturalOrder) { it.name })

private fun namesThatDifferOnlyInTheirExtension(sounds: List<File>): Set<String> =
    sounds.groupBy { it.nameWithoutExtension.lowercase() }.values.filter { it.size > 1 }.flatten().mapTo(HashSet()) { it.name }

private class ExportItem(val source: File, format: ExportFormat, inFull: Set<String>, val skipIfSaved: Boolean) {
    val fullName = "${source.name}.${format.extension}"
    val name = if (source.name in inFull) fullName else "${source.nameWithoutExtension}.${format.extension}"
}

private fun ExportRequest.items(): List<ExportItem> = sources.flatMap { source ->
    if (source.isDirectory) {
        val sounds = soundFilesIn(source)
        val inFull = namesThatDifferOnlyInTheirExtension(sounds)
        sounds.map { ExportItem(it, format, inFull, skipIfSaved = true) }
    } else {
        val beside = if (format == ExportFormat.MP3) source.absoluteFile.parentFile?.let(::soundFilesIn).orEmpty() else emptyList()
        listOf(ExportItem(source, format, namesThatDifferOnlyInTheirExtension(beside), skipIfSaved = false))
    }
}

@Singleton
internal class ExportJobs @Inject constructor(
    private val exporter: MediaExporter,
    private val pending: PendingFiles,
    private val index: MediaIndex,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _progress = MutableStateFlow<ExportProgress?>(null)
    val progress: StateFlow<ExportProgress?> = _progress.asStateFlow()
    private val _summary = MutableStateFlow<ExportSummary?>(null)
    val summary: StateFlow<ExportSummary?> = _summary.asStateFlow()

    @Volatile
    private var stopping = false

    fun start(request: ExportRequest): Boolean {
        if (!_progress.compareAndSet(null, ExportProgress(request.format))) return false
        stopping = false
        scope.launch {
            try {
                val finished = saveAll(request)
                index.add(finished.saved)
                _summary.value = finished
            } finally {
                _progress.value = null
            }
        }
        return true
    }

    fun cancel() {
        stopping = true
    }

    fun consumeSummary() {
        _summary.value = null
    }

    private fun saveAll(request: ExportRequest): ExportSummary {
        val items = request.items()
        var summary = ExportSummary(request.format)
        items.forEachIndexed { position, item ->
            if (stopping) return summary.copy(cancelled = true)
            _progress.value = ExportProgress(request.format, item.source.name, position, items.size)
            summary = try {
                save(item, request, summary)
            } catch (_: IOException) {
                summary.copy(failures = summary.failures + ExportStatus.WRITE_FAILED)
            }
        }
        return summary
    }

    private fun save(item: ExportItem, request: ExportRequest, summary: ExportSummary): ExportSummary {
        val folder = item.source.absoluteFile.parentFile ?: throw IOException("${item.source} has no folder")
        if (item.skipIfSaved && namesIn(folder).let { item.name in it || item.fullName in it }) return summary.copy(skipped = summary.skipped + 1)
        return pending.use(folder) { unfinished ->
            when (val status = write(item.source, request, unfinished)) {
                ExportStatus.DONE -> {
                    val saved = saveUnderFreeName(unfinished, folder, item.name, item.skipIfSaved)
                    if (saved != null) summary.copy(saved = summary.saved + saved) else summary.copy(skipped = summary.skipped + 1)
                }
                ExportStatus.CANCELLED -> summary.copy(cancelled = true)
                else -> summary.copy(failures = summary.failures + status)
            }
        }
    }

    private fun write(source: File, request: ExportRequest, target: File): ExportStatus {
        val monitor = ExportMonitor { fraction ->
            val shown = (fraction * PROGRESS_STEPS).toInt().toFloat() / PROGRESS_STEPS
            _progress.update { it?.copy(fraction = shown) }
            !stopping
        }
        return when (request.format) {
            ExportFormat.GIF -> exporter.saveGif(source, GifClip(startMs = 0, endMs = null, maxSide = GIF_FILE_MAX_SIDE), target, monitor)
            ExportFormat.MP3 -> exporter.saveMp3(source, request.audioStream, target, monitor)
        }
    }
}
