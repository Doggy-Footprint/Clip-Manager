package com.doggy.clip_manager.feature.backup

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream

private const val TAG = "BackupDocument"
private const val WRITE_AND_TRUNCATE = "wt"

internal fun ContentResolver.openDocument(document: Uri): InputStream =
    openInputStream(document) ?: throw FileNotFoundException("the provider of $document returned nothing")

internal class TargetDocument(private val resolver: ContentResolver, private val document: Uri, private val earlierContent: File) {
    fun keepEarlierContent() {
        resolver.openDocument(document).use { earlier -> earlierContent.outputStream().use(earlier::copyTo) }
    }

    fun overwrite(content: File) {
        val output = resolver.openOutputStream(document, WRITE_AND_TRUNCATE)
            ?: throw FileNotFoundException("the provider of $document returned nothing")
        output.use { content.inputStream().use { from -> from.copyTo(it) } }
    }

    fun removeIfItWasEmpty(): Boolean = earlierContent.length() == 0L && succeeds { DocumentsContract.deleteDocument(resolver, document) }

    fun restore(): Boolean = removeIfItWasEmpty() || succeeds {
        overwrite(earlierContent)
        true
    }

    private fun succeeds(cleanUp: () -> Boolean): Boolean = try {
        cleanUp()
    } catch (e: Exception) {
        Log.w(TAG, "a document was not cleaned up after a failed export", e)
        false
    }
}
