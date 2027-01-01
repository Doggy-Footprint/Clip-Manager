package com.doggy.clip_manager.feature.pickdocument

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.CancellationSignal
import android.provider.OpenableColumns
import android.util.Log
import com.doggy.clip_manager.core.extension.IncomingFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import kotlin.coroutines.resume

private const val LOG_TAG = "PickDocument"

internal enum class DocumentCheck { READABLE, UNSUPPORTED, UNREADABLE }

internal class DocumentChecker @Inject constructor(@ApplicationContext private val context: Context) {
    private val resolver: ContentResolver get() = context.contentResolver

    suspend fun check(document: Uri): DocumentCheck = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { waiting ->
            val signal = CancellationSignal()
            waiting.invokeOnCancellation { signal.cancel() }
            waiting.resume(ask(document, signal))
        }
    }

    private fun ask(document: Uri, signal: CancellationSignal): DocumentCheck = try {
        val file = IncomingFile(document.toString(), nameOf(document, signal), resolver.getType(document), readablePath = null)
        when {
            file.route() == null -> DocumentCheck.UNSUPPORTED
            opens(document, signal) -> DocumentCheck.READABLE
            else -> DocumentCheck.UNREADABLE
        }
    } catch (e: IOException) {
        unreadable(e)
    } catch (e: RuntimeException) {
        unreadable(e)
    }

    private fun opens(document: Uri, signal: CancellationSignal): Boolean =
        resolver.openFileDescriptor(document, "r", signal)?.use { true } ?: false

    private fun unreadable(error: Exception): DocumentCheck {
        Log.w(LOG_TAG, "the storage app did not serve the document", error)
        return DocumentCheck.UNREADABLE
    }

    private fun nameOf(document: Uri, signal: CancellationSignal): String =
        resolver.query(document, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null, signal)?.use { row ->
            val column = row.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (column >= 0 && row.moveToFirst()) row.getString(column) else null
        } ?: document.lastPathSegment.orEmpty()
}
