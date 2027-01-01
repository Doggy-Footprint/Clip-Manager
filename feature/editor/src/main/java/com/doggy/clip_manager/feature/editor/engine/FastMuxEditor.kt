package com.doggy.clip_manager.feature.editor.engine

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.nio.ByteBuffer
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private const val SAMPLE_BUFFER_BYTES = 4 * 1024 * 1024
private const val FULL_TURN_DEGREES = 360
private const val VORBIS_PAGE_SAMPLES_SUFFIX_BYTES = 4

private class CopiedTrack(val muxerTrack: Int, val suffixBytes: Int)

internal object FastMuxEditor {

    suspend fun edit(
        probe: ProbeResult,
        container: CopyContainer,
        keepRanges: List<TimeRange>,
        removeAudio: Boolean,
        turn: QuarterTurn,
        outputPath: String,
        onProgress: suspend (Float) -> Unit,
    ) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(probe.path)
            MediaMuxer(outputPath, container.muxerFormat).writeToEnd { muxer ->
                muxer.setOrientationHint((probe.video.rotation + turn.degrees) % FULL_TURN_DEGREES)
                val sources = listOf(probe.video) + if (removeAudio) emptyList() else probe.audio
                val tracks = sources.associate { source ->
                    extractor.selectTrack(source.index)
                    source.index to CopiedTrack(muxer.addTrack(source.format), suffixBytesOf(source))
                }
                muxer.start()
                copyRanges(extractor, muxer, tracks, keepRanges, sampleBufferFor(sources), onProgress)
            }
        } finally {
            extractor.release()
        }
    }

    private suspend fun copyRanges(
        extractor: MediaExtractor,
        muxer: MediaMuxer,
        tracks: Map<Int, CopiedTrack>,
        ranges: List<TimeRange>,
        buffer: ByteBuffer,
        onProgress: suspend (Float) -> Unit,
    ) {
        val bufferInfo = MediaCodec.BufferInfo()
        val boundariesUs = EditPlanner.outputBoundariesUs(ranges)
        for ((index, range) in ranges.withIndex()) {
            if (range.startUs > 0) extractor.seekTo(range.startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            while (extractor.sampleTrackIndex >= 0) {
                currentCoroutineContext().ensureActive()
                val sampleTime = extractor.sampleTime
                if (sampleTime >= range.endUs) break
                val track = tracks[extractor.sampleTrackIndex]
                if (track != null && sampleTime >= range.startUs) {
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0) - track.suffixBytes
                    if (size < 0) break
                    bufferInfo.set(0, size, boundariesUs[index] + (sampleTime - range.startUs), toBufferFlags(extractor.sampleFlags))
                    muxer.writeSampleData(track.muxerTrack, buffer, bufferInfo)
                }
                extractor.advance()
            }
            onProgress((boundariesUs[index + 1].toFloat() / boundariesUs.last().coerceAtLeast(1)).coerceIn(0f, 1f))
        }
    }

    private fun suffixBytesOf(track: ProbedTrack): Int =
        if (track.source().mime == MediaFormat.MIMETYPE_AUDIO_VORBIS) VORBIS_PAGE_SAMPLES_SUFFIX_BYTES else 0

    private fun sampleBufferFor(tracks: List<ProbedTrack>): ByteBuffer =
        ByteBuffer.allocateDirect(maxOf(SAMPLE_BUFFER_BYTES, tracks.maxOf { it.format.intOrZero(MediaFormat.KEY_MAX_INPUT_SIZE) }))

    private inline fun MediaMuxer.writeToEnd(write: (MediaMuxer) -> Unit) {
        var finished = false
        try {
            write(this)
            stop()
            finished = true
        } finally {
            if (finished) release() else discard()
        }
    }

    private fun MediaMuxer.discard() {
        try {
            stop()
        } catch (_: IllegalStateException) {
        }
        try {
            release()
        } catch (_: IllegalStateException) {
        }
    }

    private fun toBufferFlags(sampleFlags: Int): Int =
        if (sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
}
