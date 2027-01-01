package com.doggy.clip_manager.feature.cleanup

import android.os.Build
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import androidx.annotation.RequiresApi
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes

internal val File.pathIgnoringCase: String get() = path.lowercase()

internal data class FileCopy(val file: File, val sizeBytes: Long, val modifiedMillis: Long, val identity: Any) {
    fun isUnchanged(now: FileCopy?): Boolean =
        now != null && file == now.file && sizeBytes == now.sizeBytes && modifiedMillis == now.modifiedMillis

    companion object {
        fun of(file: File): FileCopy? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ofAttributes(file) else ofStat(file)

        @RequiresApi(Build.VERSION_CODES.O)
        private fun ofAttributes(file: File): FileCopy? = try {
            val path = file.toPath()
            val attributes = Files.readAttributes(path, BasicFileAttributes::class.java)
            val identity = attributes.fileKey()
            if (identity == null || !attributes.isRegularFile || Files.isSymbolicLink(path)) {
                null
            } else {
                FileCopy(file, attributes.size(), attributes.lastModifiedTime().toMillis(), identity)
            }
        } catch (_: IOException) {
            null
        }

        private fun ofStat(file: File): FileCopy? = try {
            val stat = Os.lstat(file.path)
            if (OsConstants.S_ISREG(stat.st_mode)) {
                FileCopy(file, stat.st_size, stat.st_mtime * 1_000, stat.st_dev to stat.st_ino)
            } else {
                null
            }
        } catch (_: ErrnoException) {
            null
        }
    }
}
