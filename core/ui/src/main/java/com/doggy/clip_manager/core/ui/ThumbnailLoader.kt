package com.doggy.clip_manager.core.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Returns null whenever no thumbnail can be produced; implementations must not throw for decode failures. */
fun interface ThumbnailLoader {
    suspend fun load(file: File, sizePx: Int): Bitmap?
}

/** Overridable so UI tests can supply a fake loader without touching real media files. */
val LocalThumbnailLoader = staticCompositionLocalOf<ThumbnailLoader> { LocalFileThumbnailLoader }

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp")

fun isImageFileName(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS

object LocalFileThumbnailLoader : ThumbnailLoader {
    private const val CACHE_ENTRIES = 64
    private val cache = LruCache<String, Bitmap>(CACHE_ENTRIES)

    override suspend fun load(file: File, sizePx: Int): Bitmap? = withContext(Dispatchers.IO) {
        if (!file.isFile) return@withContext null
        val key = "${file.path}|${file.lastModified()}|$sizePx"
        cache.get(key)?.let { return@withContext it }
        val bitmap = try {
            if (isImageFileName(file.name)) decodeImage(file, sizePx) else decodeVideo(file, sizePx)
        } catch (_: java.io.IOException) {
            null
        } catch (_: RuntimeException) {
            // Decoders surface corrupt or unsupported media as IOException and assorted runtime exceptions.
            null
        }
        bitmap?.also { cache.put(key, it) }
    }

    private fun decodeVideo(file: File, sizePx: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return ThumbnailUtils.createVideoThumbnail(file, Size(sizePx, sizePx), null)
        }
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.path)
            val frame = retriever.frameAtTime ?: return null
            val scale = sizePx.toFloat() / maxOf(frame.width, frame.height)
            if (scale >= 1f) return frame
            return Bitmap.createScaledBitmap(
                frame,
                (frame.width * scale).toInt().coerceAtLeast(1),
                (frame.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        } finally {
            retriever.release()
        }
    }

    private fun decodeImage(file: File, sizePx: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return ThumbnailUtils.createImageThumbnail(file, Size(sizePx, sizePx), null)
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= sizePx && bounds.outHeight / (sample * 2) >= sizePx) sample *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}
