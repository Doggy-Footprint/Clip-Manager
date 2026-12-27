package com.doggy.clip_manager.feature.backup

import android.Manifest
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsProvider
import android.system.ErrnoException
import android.system.OsConstants
import androidx.test.core.app.ApplicationProvider
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.OutputStream

private const val AUTHORITY = "com.doggy.clip_manager.feature.backup.documents"

internal class TestDocuments : DocumentsProvider() {
    var deletable = true

    private val folder: File by lazy { File(ApplicationProvider.getApplicationContext<Context>().filesDir, "documents").apply { mkdirs() } }

    fun create(name: String, content: String = ""): Uri {
        file(name).writeText(content)
        return DocumentsContract.buildDocumentUri(AUTHORITY, name)
    }

    fun file(name: String) = File(folder, name)

    fun runOutOfSpace(name: String, afterBytes: Int, times: Int = 1) {
        var left = times
        shadowOf(ApplicationProvider.getApplicationContext<Context>().contentResolver)
            .registerOutputStreamSupplier(DocumentsContract.buildDocumentUri(AUTHORITY, name)) {
                if (left-- > 0) FullDisk(file(name).outputStream(), afterBytes) else file(name).outputStream()
            }
    }

    override fun onCreate() = true

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        val file = file(documentId)
        if (!file.exists()) throw FileNotFoundException(documentId)
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
    }

    override fun deleteDocument(documentId: String) {
        if (!deletable) throw UnsupportedOperationException("this provider cannot delete")
        file(documentId).delete()
    }

    override fun queryRoots(projection: Array<String>?): Cursor? = null

    override fun queryDocument(documentId: String, projection: Array<String>?): Cursor? = null

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<String>?, sortOrder: String?): Cursor? = null

    private class FullDisk(private val file: OutputStream, private var room: Int) : OutputStream() {
        override fun write(byte: Int) = write(byteArrayOf(byte.toByte()), 0, 1)

        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            val fits = minOf(length, room)
            file.write(bytes, offset, fits)
            room -= fits
            if (fits < length) throw IOException("write failed", ErrnoException("write", OsConstants.ENOSPC))
        }

        override fun close() = file.close()
    }

    companion object {
        fun install(): TestDocuments = Robolectric.buildContentProvider(TestDocuments::class.java).create(
            ProviderInfo().apply {
                authority = AUTHORITY
                exported = true
                grantUriPermissions = true
                readPermission = Manifest.permission.MANAGE_DOCUMENTS
                writePermission = Manifest.permission.MANAGE_DOCUMENTS
            },
        ).get()
    }
}
