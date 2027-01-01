package com.doggy.clip_manager.feature.collections

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.doggy.clip_manager.core.data.NaturalOrder
import com.doggy.clip_manager.core.data.operation.ArchiveEntry
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.ui.ThumbnailLoader
import com.doggy.clip_manager.core.ui.isImageFileName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val CACHED_COVERS = 64
private const val MAC_METADATA_FOLDER = "__MACOSX"

internal class ComicCovers(private val archives: ArchiveRepository) {
    private val cache = LruCache<String, Bitmap>(CACHED_COVERS)

    fun orElse(others: ThumbnailLoader) = ThumbnailLoader { file, sizePx ->
        if (ViewerKind.of(file.name) == ViewerKind.CBZ) load(file, sizePx) else others.load(file, sizePx)
    }

    private suspend fun load(comic: File, sizePx: Int): Bitmap? = withContext(Dispatchers.IO) {
        val key = "${comic.path}|${comic.lastModified()}|$sizePx"
        cache.get(key) ?: firstPageOf(comic, "")?.let { decode(archives.open(comic, it), sizePx) }?.also { cache.put(key, it) }
    }

    private suspend fun firstPageOf(comic: File, folder: String): String? =
        archives.list(comic, folder).entries.filterNot { it.isHidden }.sortedWith(compareBy(NaturalOrder) { it.path }).firstNotNullOfOrNull {
            if (it.isDirectory) firstPageOf(comic, it.path) else it.path.takeIf(::isImageFileName)
        }

    private val ArchiveEntry.isHidden: Boolean
        get() = path.substringAfterLast('/').let { it.startsWith(".") || it == MAC_METADATA_FOLDER }

    private fun decode(page: ByteArray, sizePx: Int): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(page, 0, page.size, options)
        options.inJustDecodeBounds = false
        options.inSampleSize = generateSequence(1) { it * 2 }.first { minOf(options.outWidth, options.outHeight) / (it * 2) < sizePx }
        return BitmapFactory.decodeByteArray(page, 0, page.size, options)
    }
}
