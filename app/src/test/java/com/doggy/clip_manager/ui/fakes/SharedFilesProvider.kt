package com.doggy.clip_manager.ui.fakes

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

class SharedFilesProvider : ContentProvider() {
    private class Shared(val name: String, val type: String, val file: File)

    companion object {
        const val AUTHORITY = "com.example.chat.files"
        private val shared = mutableMapOf<String, Shared>()

        fun share(name: String, type: String, bytes: ByteArray): Uri {
            val id = "attachment-${shared.size + 1}"
            val file = File.createTempFile(id, null).apply {
                deleteOnExit()
                writeBytes(bytes)
            }
            shared[id] = Shared(name, type, file)
            return uri(id)
        }

        fun uri(id: String): Uri = Uri.parse("content://$AUTHORITY/$id")

        fun revokeAll() = shared.clear()
    }

    override fun onCreate() = true

    override fun getType(uri: Uri): String? = shared[uri.lastPathSegment]?.type

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        val file = shared[uri.lastPathSegment] ?: return null
        val columns = projection?.filter { it == OpenableColumns.DISPLAY_NAME }.orEmpty().toTypedArray()
        return MatrixCursor(columns).apply { addRow(columns.map { file.name }) }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val file = shared[uri.lastPathSegment] ?: throw FileNotFoundException("no such attachment: $uri")
        return ParcelFileDescriptor.open(file.file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw SecurityException("Permission Denial: writing $uri requires the provider be exported")
}
