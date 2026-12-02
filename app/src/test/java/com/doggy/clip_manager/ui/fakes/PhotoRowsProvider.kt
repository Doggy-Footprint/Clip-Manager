package com.doggy.clip_manager.ui.fakes

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import java.io.File
import java.io.FileNotFoundException

class PhotoRowsProvider : ContentProvider() {

    companion object {
        const val AUTHORITY = MediaStore.AUTHORITY
        private val rows = mutableMapOf<String, File>()

        fun add(file: File): Uri {
            val id = "${rows.size + 1}"
            rows[id] = file
            return Uri.parse("content://$AUTHORITY/external/images/media/$id")
        }

        fun clear() = rows.clear()
    }

    override fun onCreate() = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        val file = rows[uri.lastPathSegment] ?: return null
        val columns = projection.orEmpty().filter { it == MediaStore.MediaColumns.DATA || it == MediaStore.MediaColumns.DISPLAY_NAME }.toTypedArray()
        return MatrixCursor(columns).apply { addRow(columns.map { if (it == MediaStore.MediaColumns.DATA) file.absolutePath else file.name }) }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val file = rows[uri.lastPathSegment] ?: throw FileNotFoundException("no such photo: $uri")
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        if (rows.remove(uri.lastPathSegment)?.delete() == true) 1 else 0

    override fun getType(uri: Uri): String = "image/jpeg"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
