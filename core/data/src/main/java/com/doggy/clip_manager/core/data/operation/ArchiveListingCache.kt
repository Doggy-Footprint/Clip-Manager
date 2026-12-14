package com.doggy.clip_manager.core.data.operation

import java.io.File
import java.nio.CharBuffer
import java.security.MessageDigest

internal class ReadArchive(val entries: List<RawArchiveEntry>, val encrypted: Boolean)

private data class ListingKey(val path: String, val length: Long, val modifiedMillis: Long, val passwordDigest: String?)

internal object ArchiveListingCache {
    private const val ARCHIVES_KEPT = 4
    const val ENTRIES_KEPT = 100_000

    private val kept = LinkedHashMap<ListingKey, ReadArchive>(ARCHIVES_KEPT, 0.75f, true)

    private fun keyOf(archive: File, password: CharArray?) =
        ListingKey(archive.absolutePath, archive.length(), archive.lastModified(), password?.let(::sha256Of))

    suspend fun read(archive: File, handler: ArchiveFormatHandler, password: CharArray? = null): ReadArchive {
        val key = keyOf(archive, password)
        synchronized(kept) { kept[key] }?.let { return it }
        val fresh = ReadArchive(handler.readEntries(archive, password), handler.isEncrypted(archive))
        if (fresh.entries.size <= ENTRIES_KEPT) synchronized(kept) { keep(key, fresh) }
        return fresh
    }

    private fun keep(key: ListingKey, fresh: ReadArchive) {
        kept[key] = fresh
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

private fun sha256Of(password: CharArray): String = MessageDigest.getInstance("SHA-256")
    .apply { update(Charsets.UTF_8.encode(CharBuffer.wrap(password))) }
    .digest()
    .joinToString("") { "%02x".format(it) }
