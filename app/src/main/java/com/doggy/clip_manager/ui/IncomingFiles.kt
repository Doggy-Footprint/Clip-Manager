package com.doggy.clip_manager.ui

import android.content.ContentResolver
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.Os
import com.doggy.clip_manager.core.extension.IncomingFile
import java.io.File
import java.io.FileNotFoundException

internal class IncomingFiles(private val resolver: ContentResolver) {
    fun read(uri: Uri, type: String?): IncomingFile? = when (uri.scheme) {
        ContentResolver.SCHEME_FILE -> uri.path?.let(::File)?.takeIf(::isReadable)?.let { IncomingFile(uri.toString(), it.name, type, it.path) }
        ContentResolver.SCHEME_CONTENT -> readContent(uri, type)
        else -> null
    }

    private fun readContent(uri: Uri, type: String?): IncomingFile? {
        val descriptor = open(uri) ?: return null
        val linked = descriptor.use(::linkedPath)
        return IncomingFile(
            uri = uri.toString(),
            name = column(uri, OpenableColumns.DISPLAY_NAME) ?: uri.lastPathSegment.orEmpty(),
            mimeType = type ?: resolver.getType(uri),
            readablePath = listOfNotNull(column(uri, MediaStore.MediaColumns.DATA), linked).firstOrNull { isReadable(File(it)) },
        )
    }

    private fun open(uri: Uri): ParcelFileDescriptor? = try {
        resolver.openFileDescriptor(uri, "r")
    } catch (e: FileNotFoundException) {
        null
    } catch (e: SecurityException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    private fun linkedPath(descriptor: ParcelFileDescriptor): String? = try {
        Os.readlink("/proc/self/fd/${descriptor.fd}")
    } catch (e: ErrnoException) {
        null
    }

    private fun column(uri: Uri, name: String): String? = try {
        resolver.query(uri, arrayOf(name), null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(name)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    } catch (e: IllegalArgumentException) {
        null
    } catch (e: SecurityException) {
        null
    }

    private fun isReadable(file: File) = file.isFile && file.canRead()
}
