package com.doggy.clip_manager.feature.editor.engine

import android.media.MediaExtractor
import android.media.MediaFormat
import java.nio.ByteBuffer
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

internal class FakeSample(val timeUs: Long, val payload: String, val sync: Boolean = true)

internal class FakeTrack(val format: MediaFormat, val samples: List<FakeSample>)

private val VORBIS_SUFFIX = byteArrayOf(-1, -1, -1, -1)

@Implements(MediaExtractor::class)
class ShadowSampleExtractor {
    private val positions = sortedMapOf<Int, Int>()

    private val current: Pair<Int, FakeSample>?
        get() = positions
            .mapNotNull { (track, position) -> tracks[track].samples.getOrNull(position)?.let { track to it } }
            .minByOrNull { (_, sample) -> sample.timeUs }

    @Implementation
    fun setDataSource(path: String) = Unit

    @Implementation
    fun getTrackCount(): Int = tracks.size

    @Implementation
    fun getTrackFormat(index: Int): MediaFormat = tracks[index].format

    @Implementation
    fun selectTrack(index: Int) {
        positions[index] = 0
    }

    @Implementation
    fun seekTo(timeUs: Long, mode: Int) {
        positions.keys.toList().forEach { track ->
            val samples = tracks[track].samples
            positions[track] = samples.indexOfLast { it.sync && it.timeUs <= timeUs }.coerceAtLeast(0)
        }
    }

    @Implementation
    fun getSampleTime(): Long = current?.second?.timeUs ?: -1L

    @Implementation
    fun getSampleTrackIndex(): Int = current?.first ?: -1

    @Implementation
    fun getSampleFlags(): Int = if (current?.second?.sync == true) MediaExtractor.SAMPLE_FLAG_SYNC else 0

    @Implementation
    fun readSampleData(buffer: ByteBuffer, offset: Int): Int {
        val (track, sample) = current ?: return -1
        val vorbis = tracks[track].format.getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_VORBIS
        val bytes = sample.payload.toByteArray() + if (vorbis) VORBIS_SUFFIX else byteArrayOf()
        buffer.position(offset)
        buffer.put(bytes)
        return bytes.size
    }

    @Implementation
    fun advance(): Boolean {
        val (track, _) = current ?: return false
        positions[track] = positions.getValue(track) + 1
        return current != null
    }

    @Implementation
    fun release() = Unit

    companion object {
        internal var tracks: List<FakeTrack> = emptyList()
    }
}
