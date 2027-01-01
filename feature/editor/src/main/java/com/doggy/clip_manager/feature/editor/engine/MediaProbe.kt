package com.doggy.clip_manager.feature.editor.engine

import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File

internal data class ProbedTrack(val index: Int, val format: MediaFormat) {
    val rotation: Int
        get() = format.intOrZero(MediaFormat.KEY_ROTATION)

    fun source(): SourceTrack = SourceTrack(
        mime = format.getString(MediaFormat.KEY_MIME).orEmpty(),
        channels = format.intOrZero(MediaFormat.KEY_CHANNEL_COUNT),
        configBytes = CONFIG_KEYS.sumOf { key -> format.getByteBuffer(key)?.remaining() ?: 0 },
    )
}

internal data class ProbeResult(
    val path: String,
    val durationUs: Long,
    val width: Int,
    val height: Int,
    val video: ProbedTrack,
    val audio: List<ProbedTrack>,
) {
    fun source(): ReadableSource = ReadableSource(path, video.source(), audio.map { it.source() })
}

internal data class VideoScan(val frameTimesUs: List<Long>, val keyframesUs: List<Long>) {
    val framesReordered: Boolean
        get() = frameTimesUs.asSequence().zipWithNext().any { (decodedFirst, decodedNext) -> decodedNext < decodedFirst }
}

internal data class TrackSummary(val mime: String?, val durationUs: Long?)

internal data class TrackPick(val durationUs: Long, val videoTrack: Int?, val audioTracks: List<Int>)

internal fun pickTracks(tracks: List<TrackSummary>): TrackPick {
    val typed = tracks.withIndex().filter { it.value.mime != null }
    fun allOf(kind: String) = typed.filter { it.value.mime.orEmpty().startsWith(kind) }.map { it.index }
    return TrackPick(
        durationUs = typed.fold(0L) { longestUs, track -> maxOf(longestUs, track.value.durationUs ?: 0L) },
        videoTrack = allOf("video/").firstOrNull(),
        audioTracks = allOf("audio/"),
    )
}

internal fun MediaFormat.intOrZero(key: String): Int = if (containsKey(key)) getInteger(key) else 0

internal fun shownSize(width: Int, height: Int, rotationDegrees: Int): OutputSize =
    if (rotationDegrees % HALF_TURN_DEGREES == 0) OutputSize(width, height) else OutputSize(height, width)

private const val HALF_TURN_DEGREES = 180

private val CONFIG_KEYS = listOf("csd-0", "csd-1")

internal object MediaProbe {

    fun probe(path: String): ProbeResult {
        val file = File(path)
        if (!file.exists() || !file.canRead()) {
            throw InputNotReadableException("cannot read input: $path")
        }
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(path)
            val formats = (0 until extractor.trackCount).map(extractor::getTrackFormat)
            val pick = pickTracks(
                formats.map { format ->
                    TrackSummary(
                        mime = format.getString(MediaFormat.KEY_MIME),
                        durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else null,
                    )
                },
            )
            val videoTrack = pick.videoTrack ?: throw InputNotReadableException("no video track: $path")
            val video = ProbedTrack(videoTrack, formats[videoTrack])
            val shown = shownSize(video.format.getInteger(MediaFormat.KEY_WIDTH), video.format.getInteger(MediaFormat.KEY_HEIGHT), video.rotation)
            return ProbeResult(
                path = path,
                durationUs = pick.durationUs,
                width = shown.width,
                height = shown.height,
                video = video,
                audio = pick.audioTracks.map { ProbedTrack(it, formats[it]) },
            )
        } catch (e: InputNotReadableException) {
            throw e
        } catch (e: Exception) {
            throw InputNotReadableException("cannot open input: $path", e)
        } finally {
            extractor.release()
        }
    }

    fun scanVideo(path: String, videoTrackIndex: Int): VideoScan {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(path)
            extractor.selectTrack(videoTrackIndex)
            val frameTimesUs = mutableListOf<Long>()
            val keyframesUs = mutableListOf<Long>()
            while (extractor.sampleTrackIndex >= 0) {
                frameTimesUs.add(extractor.sampleTime)
                if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                    keyframesUs.add(extractor.sampleTime)
                }
                extractor.advance()
            }
            return VideoScan(frameTimesUs, keyframesUs)
        } finally {
            extractor.release()
        }
    }
}
