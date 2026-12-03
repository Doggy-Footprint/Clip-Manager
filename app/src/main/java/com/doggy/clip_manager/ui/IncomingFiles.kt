package com.doggy.clip_manager.ui

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.Os
import com.doggy.clip_manager.core.data.repository.FileRepository
import com.doggy.clip_manager.core.extension.IncomingFile
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

internal class IncomingFiles(private val context: Context, private val storage: FileRepository) {
    private val resolver: ContentResolver = context.contentResolver

    fun read(uri: Uri, type: String?): IncomingFile? = when (uri.scheme) {
        ContentResolver.SCHEME_FILE -> uri.path?.let(::onStorage)?.let { IncomingFile(uri.toString(), it.name, type, it.path) }
        ContentResolver.SCHEME_CONTENT -> readContent(uri, type)
        else -> null
    }

    private fun readContent(uri: Uri, type: String?): IncomingFile? {
        val descriptor = open(uri) ?: return null
        val linked = descriptor.use(::linkedPath)
        val local = listOfNotNull(column(uri, MediaStore.MediaColumns.DATA), linked).firstNotNullOfOrNull(::onStorage)
        if (local == null && servedByThisApp(uri)) return null
        return IncomingFile(
            uri = uri.toString(),
            name = column(uri, OpenableColumns.DISPLAY_NAME) ?: uri.lastPathSegment.orEmpty(),
            mimeType = type ?: resolver.getType(uri),
            readablePath = local?.path,
        )
    }

    private fun onStorage(path: String): File? = try {
        val roots = (listOf(storage.rootDir) + storage.removableVolumes.value.map { it.root }).map { it.canonicalFile }
        File(path).canonicalFile.takeIf { file -> file.isFile && file.canRead() && roots.any(file::startsWith) }
    } catch (e: IOException) {
        null
    }

    private fun servedByThisApp(uri: Uri): Boolean =
        uri.authority?.let { context.packageManager.resolveContentProvider(it, 0) }?.packageName == context.packageName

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
}
