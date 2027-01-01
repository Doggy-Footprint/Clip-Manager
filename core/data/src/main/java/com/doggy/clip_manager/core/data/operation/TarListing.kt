package com.doggy.clip_manager.core.data.operation

import org.apache.commons.compress.archivers.tar.TarArchiveEntry

private const val HEAP_PARTS_FOR_A_LISTING = 4
private const val ENTRY_HEAP_BYTES = 256L
private const val CHAR_HEAP_BYTES = 4L
private const val MAX_SYMLINKS_IN_A_ROW = 40

internal class TarListing {
    private val latest = LinkedHashMap<String, RawArchiveEntry>()
    private var heapLeft = Runtime.getRuntime().maxMemory() / HEAP_PARTS_FOR_A_LISTING
    private var position = 0

    fun add(header: TarArchiveEntry) {
        heapLeft -= ENTRY_HEAP_BYTES + CHAR_HEAP_BYTES * (header.name.length + header.linkName.length)
        if (heapLeft < 0) throw ArchiveException(ArchiveFailure.NOT_ENOUGH_MEMORY)
        val linked = if (header.isLink) latest[ArchivePaths.normalize(header.linkName)] else null
        val path = ArchivePaths.normalize(header.name)
        latest.remove(path)
        latest[path] = RawArchiveEntry(
            path = header.name.trimEnd('/'),
            isDirectory = header.isDirectory,
            size = linked?.size ?: header.size,
            symlinkTarget = if (header.isSymbolicLink) header.linkName else null,
            modifiedMillis = header.modTime.time,
            tarPlace = TarPlace(header = position, content = if (header.isLink) linked?.tarPlace?.content else position),
        )
        position++
    }

    fun entries(): List<RawArchiveEntry> = latest.values.map { entry -> fileBehind(entry)?.let { entry.withContentOf(it) } ?: entry }

    private fun fileBehind(symlink: RawArchiveEntry): RawArchiveEntry? = generateSequence(targetOf(symlink), ::targetOf)
        .take(MAX_SYMLINKS_IN_A_ROW)
        .lastOrNull()
        ?.takeIf { it.symlinkTarget == null && !it.isDirectory }

    private fun targetOf(entry: RawArchiveEntry): RawArchiveEntry? =
        entry.symlinkTarget?.let { ArchivePaths.resolveSymlink(entry.path, it) }?.let(latest::get)

    private fun RawArchiveEntry.withContentOf(file: RawArchiveEntry) = copy(size = file.size, tarPlace = tarPlace?.copy(content = file.tarPlace?.content))
}
