package com.doggy.clip_manager.core.data.operation

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import java.io.File
import java.io.InputStream
import java.io.OutputStream

internal object SevenZFormatHandler : ArchiveFormatHandler {
    private fun openRaw(archive: File, password: CharArray?): SevenZFile {
        val builder = SevenZFile.builder().setFile(archive)
        if (password != null) builder.setPassword(password)
        return try {
            builder.get()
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
    }

    private fun verifyContentPassword(archive: File, password: CharArray?) {
        val probe = openRaw(archive, password)
        try {
            var entry = probe.nextEntry
            while (entry != null) {
                if (entry.hasStream()) {
                    try {
                        probe.read(ByteArray(1))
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
        } finally {
            probe.close()
        }
    }

    private fun open(archive: File, password: CharArray?): SevenZFile {
        verifyContentPassword(archive, password)
        return openRaw(archive, password)
    }

    override fun readEntries(archive: File, password: CharArray?): List<RawArchiveEntry> =
        open(archive, password).use { file ->
            file.entries.map { RawArchiveEntry(it.name.trimEnd('/'), it.isDirectory, if (it.hasStream()) it.size else 0L) }
        }

    override fun isEncrypted(archive: File): Boolean = try {
        open(archive, null).close()
        false
    } catch (e: ArchiveException) {
        e.failure == ArchiveFailure.PASSWORD_REQUIRED
    }

    override fun reader(archive: File, password: CharArray?): ArchiveEntryReader {
        val file = open(archive, password)
        val entries = file.entries.associateBy { it.name.trimEnd('/') }
        return object : ArchiveEntryReader {
            override fun open(path: String): InputStream =
                file.getInputStream(entries[path] ?: throw ArchiveException(ArchiveFailure.CORRUPT))

            override fun storedCrc(path: String): Long? = entries[path]?.takeIf { it.hasCrc }?.crcValue

            override fun close() = file.close()
        }
    }

    override suspend fun write(target: File, entries: List<WritableArchiveEntry>) {
        SevenZOutputFile(target).use { out ->
            val sink = object : OutputStream() {
                override fun write(b: Int) = out.write(b)

                override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
            }
            for (entry in entries) {
                val archiveEntry = SevenZArchiveEntry()
                when (entry) {
                    is WritableArchiveEntry.Folder -> {
                        archiveEntry.name = entry.path.trimEnd('/') + "/"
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
