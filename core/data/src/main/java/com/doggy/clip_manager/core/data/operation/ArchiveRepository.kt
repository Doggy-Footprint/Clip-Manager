package com.doggy.clip_manager.core.data.operation

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.FileSystemException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import javax.inject.Inject

internal const val OPEN_ENTRY_MAX_BYTES = 32 * 1024 * 1024
private const val FOLDER_IN_THE_WAY = "같은 이름의 폴더에 파일이 들어 있어 덮어쓸 수 없습니다"

open class ArchiveRepository @Inject constructor() {

    fun isArchive(file: File): Boolean = ArchiveFormats.detect(file.name) != null

    open suspend fun list(archive: File, path: String = "", password: CharArray? = null): ArchiveListing =
        withContext(Dispatchers.IO) {
            val format = ArchiveFormats.detect(archive.name)
                ?: return@withContext ArchiveListing(emptyList(), readOnly = true, failureReason = ArchiveFailure.UNSUPPORTED_METHOD)
            val handler = ArchiveFormats.handlerFor(format)
            untrustedResult {
                val read = ArchiveListingCache.read(archive, handler, password)
                val (safe, refused) = read.entries.partition { it.refusal() == null }
                val dirPrefix = ArchivePaths.normalize(path)
                val direct = LinkedHashMap<String, ArchiveEntry>()
                for (entry in safe) {
                    val entryPath = ArchivePaths.normalize(entry.path)
                    if (entryPath.isEmpty() || entryPath == dirPrefix || !ArchivePaths.isUnder(entryPath, dirPrefix)) continue
                    val childName = ArchivePaths.childName(entryPath, dirPrefix)
                    if (childName.isEmpty()) continue
                    val childPath = if (dirPrefix.isEmpty()) childName else "$dirPrefix/$childName"
                    val isDirectChild = childPath == entryPath
                    val existing = direct[childPath]
                    if (existing != null) {
                        if (!isDirectChild && !existing.isDirectory) direct[childPath] = ArchiveEntry(childPath, true, 0)
                        continue
                    }
                    direct[childPath] = if (isDirectChild) {
                        ArchiveEntry(childPath, entry.isDirectory, entry.size, entry.crc)
                    } else {
                        ArchiveEntry(childPath, true, 0)
                    }
                }
                ArchiveListing(direct.values.toList(), readOnly = read.encrypted || refused.isNotEmpty(), failureReason = refused.firstOrNull()?.refusal())
            }.getOrElse { e -> ArchiveListing(emptyList(), readOnly = true, failureReason = (e as? ArchiveException)?.failure ?: ArchiveFailure.CORRUPT) }
        }

    suspend fun open(archive: File, path: String, password: CharArray? = null): ByteArray =
        withContext(Dispatchers.IO) {
            ArchivePaths.refusalOf(path)?.let { throw ArchiveException(it) }
            untrustedResult {
                withEntry(archive, path, password) { reader, entry -> reader.open(entry).use { it.readAtMost(OPEN_ENTRY_MAX_BYTES) } }
            }.getOrElse { e -> throw e as? ArchiveException ?: ArchiveException(ArchiveFailure.CORRUPT) }
        }

    private suspend inline fun <T> withEntry(archive: File, path: String, password: CharArray?, read: (ArchiveEntryReader, RawArchiveEntry) -> T): T {
        val handler = handlerOf(archive)
        val wanted = ArchivePaths.normalize(path)
        val entry = ArchiveListingCache.read(archive, handler, password).entries.lastOrNull { ArchivePaths.normalize(it.path) == wanted }
            ?: throw ArchiveException(ArchiveFailure.CORRUPT)
        return handler.reader(archive, password).use { reader -> read(reader, entry) }
    }

    suspend fun extract(archive: File, path: String, destination: File, password: CharArray? = null): Result<List<File>> =
        withContext(Dispatchers.IO) { untrustedResult { extractThroughStaging(archive, path, destination, password) } }

    private suspend fun extractThroughStaging(archive: File, path: String, destination: File, password: CharArray?): List<File> {
        destination.mkdirs()
        val staging = Files.createTempDirectory(destination.toPath(), ".clip_extract").toFile()
        try {
            val name = ArchivePaths.normalize(path).substringAfterLast('/')
            unpack(archive, path, password, if (name.isEmpty()) staging else File(staging, onDiskName(name)), TransferMeter())
            return staging.listFiles().orEmpty().map { child ->
                File(destination, child.name).also { Files.move(child.toPath(), it.toPath(), StandardCopyOption.REPLACE_EXISTING) }
            }
        } finally {
            staging.deleteRecursively()
        }
    }

    internal suspend fun unpack(archive: File, path: String, password: CharArray?, target: File, meter: TransferMeter) {
        untrustedResult { unpackSelected(archive, path, password, target) { meter } }.getOrThrow()
    }

    internal suspend fun unpackAll(archive: File, password: CharArray?, target: File, onProgress: (TransferProgress) -> Unit): Boolean =
        unpackSelected(archive, "", password, target) { entries ->
            val files = entries.filterNot { it.isDirectory }
            TransferMeter(files.sumOf { it.size.coerceAtLeast(0L) }, files.size, onProgress).also { onProgress(it.progress) }
        }

    private suspend fun unpackSelected(
        archive: File,
        path: String,
        password: CharArray?,
        target: File,
        meterFor: (List<RawArchiveEntry>) -> TransferMeter,
    ): Boolean = withContext(Dispatchers.IO) {
        val handler = handlerOf(archive)
        val prefix = ArchivePaths.normalize(path)
        val listing = handler.readListing(archive, password)
        val selected = listing.entries.filter { ArchivePaths.isUnder(ArchivePaths.normalize(it.path), prefix) }
        if (selected.isEmpty()) throw ArchiveException(ArchiveFailure.CORRUPT)
        selected.firstNotNullOfOrNull { it.refusal() }?.let { throw ArchiveException(it) }
        val meter = meterFor(selected)
        val disk = DiskPaths()
        val folders = mutableListOf<Pair<File, Long?>>()
        var unpacked: Pair<Int, File>? = null
        handler.reader(archive, password).use { reader ->
            for (entry in selected.sortedBy { it.tarPlace?.content ?: 0 }) {
                val relative = ArchivePaths.normalize(entry.path).removePrefix(prefix).trimStart('/')
                val out = if (relative.isEmpty()) target else File(target, disk.of(relative))
                if (entry.isDirectory) {
                    out.mkdirs()
                    folders += out to entry.modifiedMillis
                } else {
                    out.absoluteFile.parentFile?.mkdirs()
                    val content = entry.tarPlace?.content
                    val sameContent = unpacked?.takeIf { it.first == content }?.second
                    transferFile(out, meter, entry.modifiedMillis) { sameContent?.inputStream() ?: reader.open(entry) }
                    unpacked = content?.let { it to out }
                }
            }
        }
        folders.forEach { (out, millis) -> millis?.let(out::keepModified) }
        !listing.holdsMore
    }

    open suspend fun checksum(archive: File, path: String, password: CharArray? = null): Long? =
        withContext(Dispatchers.IO) {
            if (ArchivePaths.refusalOf(path) != null) return@withContext null
            untrustedResult {
                withEntry(archive, path, password) { reader, entry -> reader.storedCrc(entry) ?: reader.open(entry).use { crc32Of(it) } }
            }.getOrNull()
        }

    suspend fun edit(archive: File, edits: List<ArchiveEdit>, meter: TransferMeter = TransferMeter()): Result<Unit> =
        withContext(Dispatchers.IO) { untrustedResult { rewrite(archive, edits, meter) } }

    private suspend fun rewrite(archive: File, edits: List<ArchiveEdit>, meter: TransferMeter) = try {
        replaceWithEdited(archive, edits, meter)
    } catch (e: Exception) {
        throw rewriteFailureOf(e)
    }

    private suspend fun replaceWithEdited(archive: File, edits: List<ArchiveEdit>, meter: TransferMeter) {
        val handler = handlerOf(archive)
        if (handler.isEncrypted(archive)) throw ArchiveException(ArchiveFailure.PASSWORD_REQUIRED)
        val listing = handler.readListing(archive, null)
        if (listing.holdsMore) throw ArchiveException(ArchiveFailure.CORRUPT)
        val raw = listing.entries
        raw.firstNotNullOfOrNull { ArchivePaths.refusalOf(it.path) }?.let { throw ArchiveException(it) }
        val tree = LinkedHashMap<String, EntrySource>()
        for (entry in raw) {
            val path = ArchivePaths.normalize(entry.path)
            if (path.isNotEmpty()) tree[path] = EntrySource.Original(entry)
        }
        val scratch = mutableListOf<File>()
        val rewritten = Files.createTempFile(archive.absoluteFile.parentFile.toPath(), ".clip-edit", ".tmp").toFile()
        try {
            handler.reader(archive, null).use { reader ->
                for (edit in edits) tree.applyEdit(edit, reader, archive, scratch)
                if (tree.hasAPastedFileInPlaceOfAFolder()) throw UserFacingException(FOLDER_IN_THE_WAY)
                handler.write(rewritten, tree.map { (path, source) -> source.writable(path, reader, meter) })
            }
            beforeReplace(rewritten, archive)
            if (!rewritten.renameTo(archive)) Files.move(rewritten.toPath(), archive.toPath(), StandardCopyOption.REPLACE_EXISTING)
            ArchiveListingCache.forget(archive)
        } finally {
            rewritten.delete()
            scratch.forEach { it.delete() }
        }
    }

    protected open fun beforeReplace(completed: File, original: File) = Unit

    private fun handlerOf(archive: File): ArchiveFormatHandler =
        ArchiveFormats.handlerFor(ArchiveFormats.detect(archive.name) ?: throw ArchiveException(ArchiveFailure.UNSUPPORTED_METHOD))
}

private fun rewriteFailureOf(error: Exception): Exception {
    val storage = storageFailureOf(error)
    return when {
        error is CancellationException || error is ArchiveException || error is UserFacingException -> error
        storage != null -> UserFacingException(storage.message, error)
        error is FileSystemException -> error
        else -> ArchiveException(ArchiveFailure.CORRUPT)
    }
}

private sealed interface EntrySource {
    data class Original(val entry: RawArchiveEntry) : EntrySource

    data class Disk(val file: File) : EntrySource

    data object Folder : EntrySource
}

private fun EntrySource.writable(path: String, reader: ArchiveEntryReader, meter: TransferMeter): WritableArchiveEntry = when (this) {
    is EntrySource.Original -> EntryOrigin(entry, reader).let { origin ->
        if (entry.isDirectory) WritableArchiveEntry.Folder(path, origin) else WritableArchiveEntry.Data(path, entry.size, TransferMeter(), origin) { reader.open(entry) }
    }
    is EntrySource.Disk -> WritableArchiveEntry.Data(path, file.length(), meter) { file.inputStream() }
    EntrySource.Folder -> WritableArchiveEntry.Folder(path)
}

private suspend fun LinkedHashMap<String, EntrySource>.applyEdit(
    edit: ArchiveEdit,
    reader: ArchiveEntryReader,
    archive: File,
    scratch: MutableList<File>,
) {
    when (edit) {
        is ArchiveEdit.Delete -> removeSubtree(ArchivePaths.normalize(edit.path))
        is ArchiveEdit.Rename -> {
            val from = ArchivePaths.normalize(edit.path)
            val parent = from.substringBeforeLast('/', "")
            renameSubtree(this, from, if (parent.isEmpty()) edit.newName else "$parent/${edit.newName}")
        }
        is ArchiveEdit.Copy -> copySubtree(this, ArchivePaths.normalize(edit.path), ArchivePaths.normalize(edit.target))
        is ArchiveEdit.Move -> {
            val from = ArchivePaths.normalize(edit.path)
            copySubtree(this, from, ArchivePaths.normalize(edit.target))
            removeSubtree(from)
        }
        is ArchiveEdit.Paste -> {
            val dir = ArchivePaths.normalize(edit.targetDir)
            this[if (dir.isEmpty()) edit.name else "$dir/${edit.name}"] = EntrySource.Disk(edit.file)
        }
        is ArchiveEdit.PasteFolder -> {
            val path = ArchivePaths.normalize(edit.path)
            val alreadyAFolder = (this[path] as? EntrySource.Original)?.entry?.isDirectory == true
            if (!alreadyAFolder) this[path] = EntrySource.Folder
        }
        is ArchiveEdit.CreateZip -> {
            val selected = edit.paths.map(ArchivePaths::normalize).flatMap { root -> keys.filter { ArchivePaths.isUnder(it, root) } }.distinct()
            val nested = File.createTempFile(".clip-nested", ".zip", archive.parentFile).also { scratch += it }
            ZipFormatHandler.write(nested, selected.mapNotNull { path -> this[path]?.writable(path, reader, TransferMeter()) })
            this[ArchivePaths.normalize(edit.target)] = EntrySource.Disk(nested)
        }
    }
}

private fun Map<String, EntrySource>.hasAPastedFileInPlaceOfAFolder(): Boolean {
    val folders = HashSet<String>()
    for (path in keys) {
        var folder = path.substringBeforeLast('/', "")
        while (folder.isNotEmpty() && folders.add(folder)) folder = folder.substringBeforeLast('/', "")
    }
    return any { (path, source) -> source is EntrySource.Disk && path in folders }
}

private fun RawArchiveEntry.refusal(): ArchiveFailure? = ArchivePaths.refusalOf(path)
    ?: ArchiveFailure.UNSAFE_ENTRY.takeIf { symlinkTarget != null && ArchivePaths.resolveSymlink(path, symlinkTarget) == null }

private fun <V> LinkedHashMap<String, V>.removeSubtree(root: String) {
    keys.removeAll { ArchivePaths.isUnder(it, root) }
}

private fun <V> renameSubtree(entries: LinkedHashMap<String, V>, from: String, to: String) {
    val keys = entries.keys.filter { it == from || ArchivePaths.isUnder(it, from) }
    for (key in keys) {
        val suffix = key.removePrefix(from)
        val newKey = to + suffix
        val value = entries.remove(key)
        if (value != null) entries[newKey] = value
    }
}

private fun <V> copySubtree(entries: LinkedHashMap<String, V>, from: String, to: String) {
    val keys = entries.keys.filter { it == from || ArchivePaths.isUnder(it, from) }.toList()
    for (key in keys) {
        val suffix = key.removePrefix(from)
        val newKey = to + suffix
        entries[key]?.let { entries[newKey] = it }
    }
}
