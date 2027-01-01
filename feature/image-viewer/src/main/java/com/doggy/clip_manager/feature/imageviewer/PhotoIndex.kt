package com.doggy.clip_manager.feature.imageviewer

import android.content.Context
import android.media.MediaScannerConnection
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

private const val LONGEST_SCAN_MS = 5_000L

internal fun interface PhotoIndex {
    suspend fun refresh(photo: File)
}

internal class SystemPhotoIndex @Inject constructor(@param:ApplicationContext private val context: Context) : PhotoIndex {
    override suspend fun refresh(photo: File) {
        val indexed = CompletableDeferred<Unit>()
        MediaScannerConnection.scanFile(context, arrayOf(photo.path), null) { _, _ -> indexed.complete(Unit) }
        withTimeoutOrNull(LONGEST_SCAN_MS) { indexed.await() }
    }
}
