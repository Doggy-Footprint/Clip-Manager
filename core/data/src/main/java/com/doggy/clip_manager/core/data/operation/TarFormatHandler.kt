package com.doggy.clip_manager.core.data.operation

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorOutputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream

internal enum class TarCompression { NONE, GZIP, XZ }

internal class TarFormatHandler(private val compression: TarCompression) : ArchiveFormatHandler {
    private fun input(archive: File, job: Job): InputStream {
        val base = BufferedInputStream(FileInputStream(archive).stoppedBy(job))
        return when (compression) {
            TarCompression.NONE -> base
            TarCompression.GZIP -> GzipCompressorInputStream(base)
            TarCompression.XZ -> XZCompressorInputStream(base)
        }
    }

    private fun output(target: File): OutputStream {
        val base = BufferedOutputStream(FileOutputStream(target))
        return when (compression) {
            TarCompression.NONE -> base
            TarCompression.GZIP -> GzipCompressorOutputStream(base)
            TarCompression.XZ -> XZCompressorOutputStream(base)
        }
    }

    override suspend fun readEntries(archive: File, password: CharArray?): List<RawArchiveEntry> = try {
        TarArchiveInputStream(input(archive, currentCoroutineContext().job)).use { tar ->
            val entries = mutableListOf<RawArchiveEntry>()
            var entry: TarArchiveEntry? = tar.nextEntry
            while (entry != null) {
                entries += RawArchiveEntry(
                    path = entry.name.trimEnd('/'),
                    isDirectory = entry.isDirectory,
                    size = entry.size,
                    symlinkTarget = if (entry.isSymbolicLink) entry.linkName else null,
                    modifiedMillis = entry.modTime.time,
                )
                entry = tar.nextEntry
            }
            entries
        }
    } catch (e: ArchiveException) {
        throw e
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw ArchiveException(ArchiveFailure.CORRUPT)
    }

    override fun isEncrypted(archive: File): Boolean = false

    override fun reader(archive: File, password: CharArray?): ArchiveEntryReader = TarEntryReader { TarArchiveInputStream(input(archive, NonCancellable)) }

    override suspend fun write(target: File, entries: List<WritableArchiveEntry>) {
        TarArchiveOutputStream(output(target)).use { tar ->
            tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_GNU)
            tar.setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
            for (entry in entries) {
                when (entry) {
                    is WritableArchiveEntry.Folder -> tar.putArchiveEntry(TarArchiveEntry(entry.path.trimEnd('/') + "/"))
                    is WritableArchiveEntry.Data -> {
                        tar.putArchiveEntry(TarArchiveEntry(entry.path).apply { size = entry.size })
                        entry.writeTo(tar)
                    }
                }
                tar.closeArchiveEntry()
            }
            tar.finish()
        }
    }
}

private class TarEntryReader(private val reopen: () -> TarArchiveInputStream) : ArchiveEntryReader {
    private var tar = reopen()

    override fun open(path: String): InputStream {
        val wanted = ArchivePaths.normalize(path)
        if (!seek(wanted)) {
            tar.close()
            tar = reopen()
            if (!seek(wanted)) throw ArchiveException(ArchiveFailure.CORRUPT)
        }
        return object : FilterInputStream(tar) {
            override fun close() = Unit
        }
    }

    override fun storedCrc(path: String): Long? = null

    override fun close() = tar.close()

    private fun seek(wanted: String): Boolean {
        while (true) {
            val entry = tar.nextEntry ?: return false
            if (ArchivePaths.normalize(entry.name) == wanted) return true
        }
    }
}
