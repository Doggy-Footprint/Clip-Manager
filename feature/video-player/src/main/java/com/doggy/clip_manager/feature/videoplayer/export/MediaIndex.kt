package com.doggy.clip_manager.feature.videoplayer.export

import android.content.Context
import android.media.MediaScannerConnection
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject

private const val LONGEST_SCAN_MS = 5_000L

internal fun interface MediaIndex {
    suspend fun add(files: List<File>)
}

internal class SystemMediaIndex @Inject constructor(@param:ApplicationContext private val context: Context) : MediaIndex {
    override suspend fun add(files: List<File>) {
        if (files.isEmpty()) return
        val remaining = AtomicInteger(files.size)
        val indexed = CompletableDeferred<Unit>()
        MediaScannerConnection.scanFile(context, files.map { it.path }.toTypedArray(), null) { _, _ ->
            if (remaining.decrementAndGet() == 0) indexed.complete(Unit)
        }
        withTimeoutOrNull(LONGEST_SCAN_MS) { indexed.await() }
    }
}
