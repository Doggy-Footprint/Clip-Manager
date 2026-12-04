package com.doggy.clip_manager.core.data.operation

import java.io.File

internal class ReadArchive(val entries: List<RawArchiveEntry>, val encrypted: Boolean)

private data class ArchiveVersion(val path: String, val length: Long, val modifiedMillis: Long)

internal object ArchiveListingCache {
    private const val ARCHIVES_KEPT = 4

    private val kept = object : LinkedHashMap<ArchiveVersion, ReadArchive>(ARCHIVES_KEPT, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<ArchiveVersion, ReadArchive>) = size > ARCHIVES_KEPT
    }

    private fun versionOf(archive: File) = ArchiveVersion(archive.absolutePath, archive.length(), archive.lastModified())

    fun read(archive: File, handler: ArchiveFormatHandler): ReadArchive {
        val version = versionOf(archive)
        synchronized(kept) { kept[version] }?.let { return it }
        val fresh = ReadArchive(handler.readEntries(archive, null), handler.isEncrypted(archive))
        synchronized(kept) { kept[version] = fresh }
        return fresh
    }

    fun forget(archive: File) {
        val path = archive.absolutePath
        synchronized(kept) { kept.keys.removeAll { it.path == path } }
    }
}
