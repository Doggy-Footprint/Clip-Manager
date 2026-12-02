package com.doggy.clip_manager.feature.editor.engine

import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File

internal data class ProbeResult(
    val durationUs: Long,
    val width: Int,
    val height: Int,
    val videoTrackIndex: Int,
    val videoFormat: MediaFormat,
    val audioTrackIndex: Int?,
    val audioFormat: MediaFormat?,
)

internal data class TrackSummary(val mime: String?, val durationUs: Long?)

internal data class TrackPick(val durationUs: Long, val videoTrack: Int?, val audioTrack: Int?)

internal fun pickTracks(tracks: List<TrackSummary>): TrackPick {
    val typed = tracks.withIndex().filter { it.value.mime != null }
    fun firstOf(kind: String) = typed.firstOrNull { it.value.mime.orEmpty().startsWith(kind) }?.index
    return TrackPick(
        durationUs = typed.fold(0L) { longestUs, track -> maxOf(longestUs, track.value.durationUs ?: 0L) },
        videoTrack = firstOf("video/"),
        audioTrack = firstOf("audio/"),
    )
}

internal val MUXER_COPYABLE_VIDEO_MIME = setOf(MediaFormat.MIMETYPE_VIDEO_AVC, MediaFormat.MIMETYPE_VIDEO_HEVC)
internal val MUXER_COPYABLE_AUDIO_MIME = setOf(MediaFormat.MIMETYPE_AUDIO_AAC)

internal object MediaProbe {

    fun probe(path: String): ProbeResult {
        val file = File(path)
        if (!file.exists() || !file.canRead()) {
            throw InputNotReadableException("cannot read input: $path")
        }
        val extractor = MediaExtractor()
        try {
            try {
                extractor.setDataSource(path)
            } catch (e: Exception) {
                throw InputNotReadableException("cannot open input: $path", e)
            }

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
            val videoFormat = formats[videoTrack]
            val width = videoFormat.getInteger(MediaFormat.KEY_WIDTH)
            val height = videoFormat.getInteger(MediaFormat.KEY_HEIGHT)
            return ProbeResult(pick.durationUs, width, height, videoTrack, videoFormat, pick.audioTrack, pick.audioTrack?.let(formats::get))
        } finally {
            extractor.release()
        }
    }

    fun videoKeyframesUs(path: String, videoTrackIndex: Int): List<Long> {
        val extractor = MediaExtractor()
        extractor.setDataSource(path)
        try {
            extractor.selectTrack(videoTrackIndex)
            val keyframes = mutableListOf<Long>()
            do {
                if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                    keyframes.add(extractor.sampleTime)
                }
            } while (extractor.advance())
            return keyframes
        } finally {
            extractor.release()
        }
    }
}
