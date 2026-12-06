package com.doggy.clip_manager.core.data.operation

import java.io.File

internal class ReadArchive(val entries: List<RawArchiveEntry>, val encrypted: Boolean)

private data class ArchiveVersion(val path: String, val length: Long, val modifiedMillis: Long)

internal object ArchiveListingCache {
    private const val ARCHIVES_KEPT = 4
    const val ENTRIES_KEPT = 100_000

    private val kept = LinkedHashMap<ArchiveVersion, ReadArchive>(ARCHIVES_KEPT, 0.75f, true)

    private fun versionOf(archive: File) = ArchiveVersion(archive.absolutePath, archive.length(), archive.lastModified())

    suspend fun read(archive: File, handler: ArchiveFormatHandler): ReadArchive {
        val version = versionOf(archive)
        synchronized(kept) { kept[version] }?.let { return it }
        val fresh = ReadArchive(handler.readEntries(archive, null), handler.isEncrypted(archive))
        if (fresh.entries.size <= ENTRIES_KEPT) synchronized(kept) { keep(version, fresh) }
        return fresh
    }

    private fun keep(version: ArchiveVersion, fresh: ReadArchive) {
        kept[version] = fresh
        val leastRecentFirst = kept.values.iterator()
        while (kept.size > ARCHIVES_KEPT || kept.values.sumOf { it.entries.size } > ENTRIES_KEPT) {
            leastRecentFirst.next()
            leastRecentFirst.remove()
        }
    }

    fun forget(archive: File) {
        val path = archive.absolutePath
        synchronized(kept) { kept.keys.removeAll { it.path == path } }
    }
}
