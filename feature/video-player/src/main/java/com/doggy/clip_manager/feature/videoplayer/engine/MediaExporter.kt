package com.doggy.clip_manager.feature.videoplayer.engine

import java.io.File

internal enum class ExportStatus { DONE, CANCELLED, UNREADABLE, NOTHING_TO_EXPORT, NO_SPACE, WRITE_FAILED }

internal fun interface ExportMonitor {
    fun keepGoing(progress: Float): Boolean
}

internal data class GifClip(val startMs: Long, val endMs: Long?, val maxSide: Int)

internal interface MediaExporter {
    fun saveFrame(source: File, positionMs: Long, maxSide: Int, target: File, monitor: ExportMonitor): ExportStatus

    fun saveGif(source: File, clip: GifClip, target: File, monitor: ExportMonitor): ExportStatus

    fun saveMp3(source: File, audioStream: Int?, target: File, monitor: ExportMonitor): ExportStatus
}
