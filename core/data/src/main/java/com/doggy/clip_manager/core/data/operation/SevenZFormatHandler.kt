package com.doggy.clip_manager.core.data.operation

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import org.apache.commons.compress.MemoryLimitException
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.OutputStream

internal fun lzmaMemoryLimitKb(maxHeapBytes: Long = Runtime.getRuntime().maxMemory()): Int = (maxHeapBytes / 4 * 3 / 1024).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

internal object SevenZFormatHandler : ArchiveFormatHandler {
    private fun openRaw(archive: File, password: CharArray?, job: Job): SevenZFile =
        try {
            val builder = SevenZFile.builder()
                .setSeekableByteChannel(FileInputStream(archive).channel.stoppedBy(job))
                .setMaxMemoryLimitKb(lzmaMemoryLimitKb())
            if (password != null) builder.setPassword(password)
            builder.get()
        } catch (e: MemoryLimitException) {
            throw ArchiveException(ArchiveFailure.NOT_ENOUGH_MEMORY)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = e.message.orEmpty().lowercase()
            when {
                password == null && (message.contains("password") || message.contains("encrypt")) ->
                    throw ArchiveException(ArchiveFailure.PASSWORD_REQUIRED)
                password != null && (message.contains("password") || message.contains("checksum") || message.contains("crc")) ->
                    throw ArchiveException(ArchiveFailure.WRONG_PASSWORD)
                else -> throw ArchiveException(ArchiveFailure.CORRUPT)
            }
        }

    private fun verifyContentPassword(archive: File, password: CharArray?, job: Job) {
        val probe = openRaw(archive, password, job)
        try {
            readFirstByte(probe, password)
        } catch (e: MemoryLimitException) {
            return
        } finally {
            probe.close()
        }
    }

    private fun readFirstByte(probe: SevenZFile, password: CharArray?) {
        var entry = probe.nextEntry
        while (entry != null) {
            if (entry.hasStream()) {
                try {
                    probe.read(ByteArray(1))
                } catch (e: MemoryLimitException) {
                    throw e
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    throw if (password == null) {
                        ArchiveException(ArchiveFailure.PASSWORD_REQUIRED)
                    } else {
                        ArchiveException(ArchiveFailure.WRONG_PASSWORD)
                    }
                }
                return
            }
            entry = probe.nextEntry
        }
    }

    private fun open(archive: File, password: CharArray?, job: Job): SevenZFile {
        verifyContentPassword(archive, password, job)
        return openRaw(archive, password, job)
    }

    override suspend fun readEntries(archive: File, password: CharArray?): List<RawArchiveEntry> =
        open(archive, password, currentCoroutineContext().job).use { file ->
            file.namedEntries(archive).map { (name, entry) ->
                RawArchiveEntry(
                    name,
                    entry.isDirectory,
                    if (entry.hasStream()) entry.size else 0L,
                    modifiedMillis = if (entry.hasLastModifiedDate) entry.lastModifiedDate.time else null,
                )
            }
        }

    private fun SevenZFile.namedEntries(archive: File): List<Pair<String, SevenZArchiveEntry>> {
        val all = entries.toList()
        val taken = all.mapNotNullTo(HashSet()) { it.storedName() }
        val stem = ArchiveFormats.stem(archive.name)
        return all.map { entry ->
            (entry.storedName() ?: nextFreeName(stem, taken, folder = true).also { taken += it }) to entry
        }
    }

    private fun SevenZArchiveEntry.storedName(): String? = name?.trimEnd('/')?.ifEmpty { null }

    override fun isEncrypted(archive: File): Boolean = try {
        open(archive, null, NonCancellable).close()
        false
    } catch (e: ArchiveException) {
        e.failure == ArchiveFailure.PASSWORD_REQUIRED
    }

    override fun reader(archive: File, password: CharArray?): ArchiveEntryReader {
        val file = open(archive, password, NonCancellable)
        return SevenZEntryReader(file, file.namedEntries(archive).associate { (name, entry) -> ArchivePaths.normalize(name) to entry })
    }

    override suspend fun write(target: File, entries: List<WritableArchiveEntry>) {
        SevenZOutputFile(target).use { out ->
            val sink = object : OutputStream() {
                override fun write(b: Int) = out.write(b)

                override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
            }
            for (entry in entries) {
                val archiveEntry = SevenZArchiveEntry()
                entry.original()?.let(archiveEntry::keepFactsOf)
                when (entry) {
                    is WritableArchiveEntry.Folder -> {
                        archiveEntry.name = entry.path.trimEnd('/')
                        archiveEntry.isDirectory = true
                        out.putArchiveEntry(archiveEntry)
                    }
                    is WritableArchiveEntry.Data -> {
                        archiveEntry.name = entry.path
                        archiveEntry.size = entry.size
                        out.putArchiveEntry(archiveEntry)
                        entry.writeTo(sink)
                    }
                }
                out.closeArchiveEntry()
            }
        }
    }
}

private fun WritableArchiveEntry.original(): SevenZArchiveEntry? = origin?.let { (it.reader as? SevenZEntryReader)?.entryAt(it.entry.path) }

private fun SevenZArchiveEntry.keepFactsOf(original: SevenZArchiveEntry) {
    if (original.hasLastModifiedDate) lastModifiedTime = original.lastModifiedTime
    if (original.hasCreationDate) creationTime = original.creationTime
    if (original.hasAccessDate) accessTime = original.accessTime
    hasWindowsAttributes = original.hasWindowsAttributes
    windowsAttributes = original.windowsAttributes
}

private class SevenZEntryReader(private val file: SevenZFile, private val entries: Map<String, SevenZArchiveEntry>) : ArchiveEntryReader {
    override fun open(entry: RawArchiveEntry): InputStream = try {
        file.getInputStream(entryAt(entry.path) ?: throw ArchiveException(ArchiveFailure.CORRUPT))
    } catch (e: MemoryLimitException) {
        throw ArchiveException(ArchiveFailure.NOT_ENOUGH_MEMORY)
    }

    override fun storedCrc(entry: RawArchiveEntry): Long? = entryAt(entry.path)?.takeIf { it.hasCrc }?.crcValue

    override fun close() = file.close()

    fun entryAt(path: String): SevenZArchiveEntry? = entries[ArchivePaths.normalize(path)]
}
