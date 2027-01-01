package com.doggy.clip_manager.core.data.operation

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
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
import java.io.InputStream
import java.io.OutputStream

private const val HEAP_PARTS_FOR_A_LISTING = 4
private const val ENTRY_HEAP_BYTES = 128L
private const val CHAR_HEAP_BYTES = 2L

internal enum class TarCompression { NONE, GZIP, XZ }

internal class TarFormatHandler(private val compression: TarCompression) : ArchiveFormatHandler {
    private fun input(archive: File, job: Job): InputStream {
        val base = BufferedInputStream(FileInputStream(archive).stoppedBy(job))
        return when (compression) {
            TarCompression.NONE -> base
            TarCompression.GZIP -> GzipCompressorInputStream(base)
            TarCompression.XZ -> XZCompressorInputStream(base, false, lzmaMemoryLimitKb())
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
        TarWalker(input(archive, currentCoroutineContext().job)).use { tar ->
            var heapLeft = Runtime.getRuntime().maxMemory() / HEAP_PARTS_FOR_A_LISTING
            generateSequence(tar::next).onEach { entry ->
                heapLeft -= ENTRY_HEAP_BYTES + CHAR_HEAP_BYTES * (entry.name.length + entry.linkName.length)
                if (heapLeft < 0) throw ArchiveException(ArchiveFailure.NOT_ENOUGH_MEMORY)
            }.map { entry ->
                RawArchiveEntry(
                    path = entry.name.trimEnd('/'),
                    isDirectory = entry.isDirectory,
                    size = entry.size,
                    symlinkTarget = if (entry.isSymbolicLink) entry.linkName else null,
                    modifiedMillis = entry.modTime.time,
                )
            }.toList()
        }
    } catch (e: ArchiveException) {
        throw e
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw ArchiveException(ArchiveFailure.CORRUPT)
    }

    override fun isEncrypted(archive: File): Boolean = false

    override fun reader(archive: File, password: CharArray?): ArchiveEntryReader = TarEntryReader { TarWalker(input(archive, NonCancellable)) }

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

private class TarEntryReader(private val reopen: () -> TarWalker) : ArchiveEntryReader {
    private var tar = reopen()

    override fun open(path: String): InputStream {
        val wanted = ArchivePaths.normalize(path)
        if (!seek(wanted)) {
            tar.close()
            tar = reopen()
            if (!seek(wanted)) throw ArchiveException(ArchiveFailure.CORRUPT)
        }
        return tar.content()
    }

    override fun storedCrc(path: String): Long? = null

    override fun close() = tar.close()

    private fun seek(wanted: String): Boolean {
        while (true) {
            val entry = tar.next() ?: return false
            if (ArchivePaths.normalize(entry.name) == wanted) return true
        }
    }
}
