package com.doggy.clip_manager.feature.videoplayer.engine

import java.io.File
import javax.inject.Inject

private const val FRAME_MAX_SIDE = 1280
private const val GIF_FRAMES_PER_SECOND = 10
private const val UNTIL_THE_END = -1L
private const val DEFAULT_AUDIO_STREAM = -1

internal class NativeExporter @Inject constructor() : MediaExporter {
    override fun saveFrame(source: File, positionMs: Long, target: File, monitor: ExportMonitor): ExportStatus =
        statusOf(nativeSaveFrame(source.path, positionMs, FRAME_MAX_SIDE, target.path, monitor))

    override fun saveGif(source: File, clip: GifClip, target: File, monitor: ExportMonitor): ExportStatus = statusOf(
        nativeSaveGif(source.path, clip.startMs, clip.endMs ?: UNTIL_THE_END, clip.maxSide, GIF_FRAMES_PER_SECOND, target.path, monitor),
    )

    override fun saveMp3(source: File, audioStream: Int?, target: File, monitor: ExportMonitor): ExportStatus =
        statusOf(nativeSaveMp3(source.path, audioStream ?: DEFAULT_AUDIO_STREAM, target.path, monitor))

    private fun statusOf(native: Int): ExportStatus = ExportStatus.entries[native]

    private external fun nativeSaveFrame(source: String, positionMs: Long, maxSide: Int, target: String, monitor: ExportMonitor): Int

    private external fun nativeSaveGif(
        source: String,
        startMs: Long,
        endMs: Long,
        maxSide: Int,
        framesPerSecond: Int,
        target: String,
        monitor: ExportMonitor,
    ): Int

    private external fun nativeSaveMp3(source: String, audioStream: Int, target: String, monitor: ExportMonitor): Int

    companion object {
        init {
            System.loadLibrary("clipplayer")
        }
    }
}
