package com.doggy.clip_manager.feature.editor.engine

import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

internal data class WrittenSample(val track: Int, val timeUs: Long, val payload: String, val keyframe: Boolean)

@Implements(MediaMuxer::class)
class ShadowRecordingMuxer {

    @Implementation
    fun __constructor__(path: String, format: Int) {
        File(path).createNewFile()
        openedFormats += format
    }

    @Implementation
    fun setOrientationHint(degrees: Int) {
        orientation = degrees
    }

    @Implementation
    fun addTrack(format: MediaFormat): Int {
        mimes += format.getString(MediaFormat.KEY_MIME).orEmpty()
        return mimes.lastIndex
    }

    @Implementation
    fun start() = Unit

    @Implementation
    fun writeSampleData(trackIndex: Int, buffer: ByteBuffer, info: MediaCodec.BufferInfo) {
        val bytes = ByteArray(info.size) { buffer.get(info.offset + it) }
        samples += WrittenSample(
            track = trackIndex,
            timeUs = info.presentationTimeUs,
            payload = String(bytes),
            keyframe = info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0,
        )
    }

    @Implementation
    fun stop() {
        beforeStop()
        if (stopFails) throw IllegalStateException("Failed to stop the muxer")
    }

    @Implementation
    fun release() = Unit

    companion object {
        internal val openedFormats = mutableListOf<Int>()
        internal val mimes = mutableListOf<String>()
        internal val samples = mutableListOf<WrittenSample>()
        internal var orientation = 0
        internal var stopFails = false
        internal var beforeStop: () -> Unit = {}

        internal fun clear() {
            openedFormats.clear()
            mimes.clear()
            samples.clear()
            orientation = 0
            stopFails = false
            beforeStop = {}
        }
    }
}
