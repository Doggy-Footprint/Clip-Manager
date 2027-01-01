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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class SharedFilesProvider : ContentProvider() {
    private class Shared(val name: String, val type: String, val file: File, val answersQueries: Boolean, val opensAfter: CountDownLatch)

    companion object {
        const val AUTHORITY = "com.example.chat.files"
        private const val LONGEST_WAIT_SECONDS = 20L
        private val shared = ConcurrentHashMap<String, Shared>()
        private val opened = CopyOnWriteArrayList<String>()
        private val named = CopyOnWriteArrayList<String>()

        val filesOpened: List<String> get() = opened
        val namesRead: List<String> get() = named

        fun share(
            name: String,
            type: String,
            bytes: ByteArray,
            answersQueries: Boolean = true,
            opensAfter: CountDownLatch = CountDownLatch(0),
        ): Uri {
            val id = "attachment-${shared.size + 1}"
            val file = File.createTempFile(id, null).apply {
                deleteOnExit()
                writeBytes(bytes)
            }
            shared[id] = Shared(name, type, file, answersQueries, opensAfter)
            return uri(id)
        }

        fun uri(id: String): Uri = Uri.parse("content://$AUTHORITY/$id")

        fun revokeAll() {
            shared.clear()
            opened.clear()
            named.clear()
        }
    }

    override fun onCreate() = true

    override fun getType(uri: Uri): String? = uri.lastPathSegment?.let(shared::get)?.type

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        val file = uri.lastPathSegment?.let(shared::get) ?: return null
        if (!file.answersQueries) throw UnsupportedOperationException("this provider only opens files")
        val columns = projection?.filter { it == OpenableColumns.DISPLAY_NAME }.orEmpty().toTypedArray()
        if (columns.isNotEmpty()) named += file.name
        return MatrixCursor(columns).apply { addRow(columns.map { file.name }) }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val file = uri.lastPathSegment?.let(shared::get) ?: throw FileNotFoundException("no such attachment: $uri")
        opened += file.name
        if (!file.opensAfter.await(LONGEST_WAIT_SECONDS, TimeUnit.SECONDS)) throw AssertionError("no test released ${file.name}")
        return ParcelFileDescriptor.open(file.file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw SecurityException("Permission Denial: writing $uri requires the provider be exported")
}
