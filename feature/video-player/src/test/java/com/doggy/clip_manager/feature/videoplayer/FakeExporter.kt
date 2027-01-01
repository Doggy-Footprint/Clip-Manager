package com.doggy.clip_manager.feature.videoplayer

import com.doggy.clip_manager.feature.videoplayer.engine.ExportMonitor
import com.doggy.clip_manager.feature.videoplayer.engine.ExportStatus
import com.doggy.clip_manager.feature.videoplayer.engine.GifClip
import com.doggy.clip_manager.feature.videoplayer.engine.MediaExporter
import java.io.File
import java.util.Collections

internal class FakeExporter : MediaExporter {
    data class Frame(val source: File, val positionMs: Long, val maxSide: Int)

    data class Gif(val source: File, val clip: GifClip)

    data class Mp3(val source: File, val audioStream: Int?)

    val calls: MutableList<Any> = Collections.synchronizedList(mutableListOf())

    @Volatile
    var write: (source: File, target: File, monitor: ExportMonitor) -> ExportStatus = ::saveEverything

    override fun saveFrame(source: File, positionMs: Long, maxSide: Int, target: File, monitor: ExportMonitor): ExportStatus {
        calls += Frame(source, positionMs, maxSide)
        return write(source, target, monitor)
    }

    override fun saveGif(source: File, clip: GifClip, target: File, monitor: ExportMonitor): ExportStatus {
        calls += Gif(source, clip)
        return write(source, target, monitor)
    }

    override fun saveMp3(source: File, audioStream: Int?, target: File, monitor: ExportMonitor): ExportStatus {
        calls += Mp3(source, audioStream)
        return write(source, target, monitor)
    }

    companion object {
        fun saveEverything(source: File, target: File, monitor: ExportMonitor): ExportStatus {
            target.writeText("made from ${source.name}")
            return if (monitor.keepGoing(1f)) ExportStatus.DONE else ExportStatus.CANCELLED
        }

        fun saveHalfUntilStopped(source: File, target: File, monitor: ExportMonitor): ExportStatus {
            target.writeText("half of ${source.name}")
            while (monitor.keepGoing(0.5f)) Thread.yield()
            return ExportStatus.CANCELLED
        }

        fun saveHalfAndEndWith(status: ExportStatus) = { source: File, target: File, _: ExportMonitor ->
            target.writeText("half of ${source.name}")
            status
        }
    }
}

internal fun contentsOf(folder: File): Map<String, String> =
    folder.walk().filter { it.isFile }.associate { it.relativeTo(folder).path to it.readText() }
