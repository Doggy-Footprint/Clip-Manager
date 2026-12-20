package com.doggy.clip_manager.feature.videoplayer

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

class TestSubtitleDocuments : ContentProvider() {
    private val documents = mutableMapOf<String, Pair<String, File>>()

    fun serve(id: String, displayName: String, file: File): Uri {
        documents[id] = displayName to file
        return Uri.parse("content://$AUTHORITY/document/$id")
    }

    override fun onCreate(): Boolean = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
        val (displayName, _) = documents[uri.lastPathSegment] ?: return null
        return MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply { addRow(arrayOf(displayName)) }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val (_, file) = documents[uri.lastPathSegment] ?: throw FileNotFoundException(uri.toString())
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        const val AUTHORITY = "com.doggy.clip_manager.feature.videoplayer.test.documents"
    }
}
