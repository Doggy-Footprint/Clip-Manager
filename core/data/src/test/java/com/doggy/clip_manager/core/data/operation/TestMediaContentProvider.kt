package com.doggy.clip_manager.core.data.operation

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

class TestMediaContentProvider : ContentProvider() {

    companion object {
        const val AUTHORITY = "com.doggy.clip_manager.test.media"
        private val storage = mutableMapOf<String, Pair<String, ByteArray>>()
        private val modifiedMillis = mutableMapOf<String, Long>()
        private val deniedIds = mutableSetOf<String>()
        private val readOnlyIds = mutableSetOf<String>()
        private val streamed = mutableMapOf<String, File>()

        fun registerStream(id: String, file: File): Uri {
            streamed[id] = file
            return Uri.parse("content://$AUTHORITY/media/$id")
        }

        fun register(id: String, displayName: String, bytes: ByteArray, modifiedMillis: Long = 0L): Uri {
            storage[id] = displayName to bytes
            this.modifiedMillis[id] = modifiedMillis
            return Uri.parse("content://$AUTHORITY/media/$id")
        }

        fun registerPermissionDenied(id: String): Uri {
            deniedIds += id
            storage[id] = "denied.bin" to ByteArray(0)
            return Uri.parse("content://$AUTHORITY/media/$id")
        }

        fun registerReadOnly(id: String, displayName: String, bytes: ByteArray): Uri {
            readOnlyIds += id
            return register(id, displayName, bytes)
        }

        fun stillPresent(id: String): Boolean = storage.containsKey(id)

        fun missingUri(id: String): Uri = Uri.parse("content://$AUTHORITY/media/$id")

        fun reset() {
            storage.clear()
            modifiedMillis.clear()
            deniedIds.clear()
            readOnlyIds.clear()
            streamed.clear()
        }
    }

    override fun onCreate() = true

    private fun idOf(uri: Uri) = uri.lastPathSegment.orEmpty()

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        val entry = storage[idOf(uri)] ?: return null
        return MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED)).apply {
            addRow(arrayOf<Any>(entry.first, entry.second.size, modifiedMillis[idOf(uri)] ?: 0L))
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val id = idOf(uri)
        if (id in deniedIds) throw SecurityException("permission denied for $id")
        streamed[id]?.let { return ParcelFileDescriptor.open(it, ParcelFileDescriptor.MODE_READ_ONLY) }
        val entry = storage[id] ?: throw FileNotFoundException("no such content: $uri")
        val temp = File.createTempFile("provider-$id", ".bin")
        temp.deleteOnExit()
        temp.writeBytes(entry.second)
        return ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String = "application/octet-stream"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
        if (idOf(uri) in readOnlyIds) throw SecurityException("Permission Denial: writing $uri requires the provider be exported")
        return 0
    }
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
