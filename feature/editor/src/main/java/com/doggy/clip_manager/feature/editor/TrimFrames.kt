package com.doggy.clip_manager.feature.editor

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import androidx.compose.runtime.staticCompositionLocalOf
import java.io.Closeable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

internal const val MAX_TRIM_FRAMES = 12

private const val EXACT_FRAME_SPACING_US = 5_000_000L

internal data class TrimFrameRequest(val path: String, val durationUs: Long, val count: Int, val boundsPx: Int) {
    val exact: Boolean
        get() = durationUs / count < EXACT_FRAME_SPACING_US

    val timesUs: List<Long>
        get() = List(count) { index -> durationUs * (2 * index + 1) / (2 * count) }
}

internal fun trimFrameCount(barWidth: Float, narrowestFrame: Float): Int =
    (barWidth / narrowestFrame).toInt().coerceIn(1, MAX_TRIM_FRAMES)

internal fun interface TrimFrames {
    fun load(request: TrimFrameRequest): Flow<Bitmap?>
}

internal interface FrameReader : Closeable {
    fun frameAt(timeUs: Long, exact: Boolean, boundsPx: Int): Bitmap?
}

internal class DecodedTrimFrames(private val open: (path: String) -> FrameReader?) : TrimFrames {
    override fun load(request: TrimFrameRequest): Flow<Bitmap?> = flow {
        open(request.path)?.use { reader ->
            request.timesUs.forEach { timeUs ->
                currentCoroutineContext().ensureActive()
                emit(reader.frameAt(timeUs, request.exact, request.boundsPx))
            }
        }
    }.flowOn(Dispatchers.IO)
}

internal class RetrieverFrameReader private constructor(private val retriever: MediaMetadataRetriever) : FrameReader {
    override fun frameAt(timeUs: Long, exact: Boolean, boundsPx: Int): Bitmap? {
        val option = if (exact) MediaMetadataRetriever.OPTION_CLOSEST else MediaMetadataRetriever.OPTION_CLOSEST_SYNC
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(timeUs, option, boundsPx, boundsPx)
            } else {
                retriever.getFrameAtTime(timeUs, option)?.shrunkTo(boundsPx)
            }
        } catch (_: RuntimeException) {
            null
        }
    }

    override fun close() = retriever.release()

    private fun Bitmap.shrunkTo(boundsPx: Int): Bitmap {
        val scale = boundsPx.toFloat() / maxOf(width, height)
        if (scale >= 1f) return this
        val shrunk = Bitmap.createScaledBitmap(
            this,
            (width * scale).toInt().coerceAtLeast(1),
            (height * scale).toInt().coerceAtLeast(1),
            true,
        )
        recycle()
        return shrunk
    }

    companion object {
        fun open(path: String): FrameReader? {
            val retriever = MediaMetadataRetriever()
            return try {
                retriever.setDataSource(path)
                RetrieverFrameReader(retriever)
            } catch (_: RuntimeException) {
                retriever.release()
                null
            }
        }
    }
}

internal val LocalTrimFrames = staticCompositionLocalOf<TrimFrames> { DecodedTrimFrames(RetrieverFrameReader::open) }
