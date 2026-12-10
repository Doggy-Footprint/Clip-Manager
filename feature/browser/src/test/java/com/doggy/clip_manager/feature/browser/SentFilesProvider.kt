package com.doggy.clip_manager.feature.browser

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

class SentFilesProvider : ContentProvider() {
    companion object {
        const val AUTHORITY = "com.example.chat.sent"
        private val sent = mutableMapOf<String, File>()

        fun send(id: String, file: File): Uri {
            sent[id] = file
            return uri(id)
        }

        fun uri(id: String): Uri = Uri.parse("content://$AUTHORITY/$id")

        fun forgetAll() = sent.clear()
    }

    override fun onCreate() = true

    override fun getType(uri: Uri): String = "application/zip"

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val file = sent[uri.lastPathSegment] ?: throw FileNotFoundException("nothing sent as $uri")
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
}
