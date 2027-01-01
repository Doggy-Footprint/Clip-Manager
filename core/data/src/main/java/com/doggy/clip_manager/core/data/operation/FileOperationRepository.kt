package com.doggy.clip_manager.core.data.operation

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.util.UUID
import javax.inject.Inject

open class FileOperationRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val archives: ArchiveRepository,
    private val identities: MediaIdentityRepository = NoOpMediaIdentityRepository,
    private val moveObservers: Set<@JvmSuppressWildcards FileMoveObserver> = emptySet(),
) {
    private val resolver: ContentResolver get() = context.contentResolver

    suspend fun copyOrMove(
        sources: List<FileOperationSource>,
        destination: OperationDestination,
        conflictPolicy: ConflictPolicy = ConflictPolicy.ASK,
        move: Boolean = false,
        meter: TransferMeter = TransferMeter(),
    ): List<OperationOutcome> = withContext(Dispatchers.IO) {
        sources.map { source -> copyOrMoveOne(source, destination, conflictPolicy, move, meter) }
    }

    private suspend fun copyOrMoveOne(
        source: FileOperationSource,
        destination: OperationDestination,
        conflictPolicy: ConflictPolicy,
        move: Boolean,
        meter: TransferMeter,
    ): OperationOutcome {
        val baseName = if (destination is OperationDestination.Directory) onDiskName(source.name) else source.name
        val existingNames = existingNamesAt(destination)
        var finalName = baseName
        if (existingNames.contains(baseName)) {
            when (conflictPolicy) {
                ConflictPolicy.ASK, ConflictPolicy.SKIP -> return nameTaken(source, conflictPolicy)
                ConflictPolicy.AUTO_RENAME -> finalName = nextFreeName(baseName, existingNames)
                ConflictPolicy.REPLACE -> Unit
            }
        }
        return outcomeOf(source) {
            when (destination) {
                is OperationDestination.Directory -> intoDirectory(source, destination.directory, finalName, conflictPolicy, move, meter)
                is OperationDestination.ArchiveDirectory -> intoArchive(source, destination, finalName, move, meter)
            }
        }
    }

    suspend fun finishMove(source: FileOperationSource): OperationOutcome = withContext(Dispatchers.IO) {
        outcomeOf(source) {
            deleteSource(source, Originals())
            movedOutcome(source)
        }
    }

    private suspend fun intoDirectory(
        source: FileOperationSource,
        directory: File,
        name: String,
        policy: ConflictPolicy,
        move: Boolean,
        meter: TransferMeter,
    ): OperationOutcome {
        val wanted = File(directory, name)
        val mayRename = policy == ConflictPolicy.REPLACE || !wanted.exists()
        if (move && source is FileOperationSource.Local && mayRename && moveWithinVolume(source.file, wanted)) {
            reportMove(source.file, wanted)
            return OperationOutcome(source, destinationName = name)
        }
        refuseOverlap(source, wanted)
        directory.mkdirs()
        val originals = Originals()
        val target = withPartial(directory) { staging ->
            val staged = File(staging.apply { mkdir() }, name)
            materialize(source, staged, meter, originals)
            val matches = if (move && source is FileOperationSource.Local) matchesEach(originals, source.file, staged) else verify(source, staged)
            currentCoroutineContext().ensureActive()
            if (!matches) throw UserFacingException("복사한 내용이 원본과 다릅니다")
            land(staged, wanted, policy) { identities.onGone(placesOf(staged, it)) }
        } ?: return nameTaken(source, policy)
        if (!move) return OperationOutcome(source, destinationName = target.name)
        currentCoroutineContext().ensureActive()
        val moved = deleteSource(source, originals)
        if (source is FileOperationSource.Local) {
            if (source.file.exists()) moved.forEach { reportMove(it, it.movedFrom(source.file, target)) } else reportMove(source.file, target)
        }
        return movedOutcome(source, target.name)
    }

    private fun nameTaken(source: FileOperationSource, policy: ConflictPolicy): OperationOutcome =
        OperationOutcome(source, conflict = policy == ConflictPolicy.ASK, skipped = policy == ConflictPolicy.SKIP)

    private suspend fun matchesEach(originals: Originals, root: File, staged: File): Boolean =
        originals.files.all { verify(FileOperationSource.Local(it), it.movedFrom(root, staged)) }

    private fun movedOutcome(source: FileOperationSource, name: String? = null): OperationOutcome =
        OperationOutcome(source, destinationName = name, error = LEFT_BEHIND.takeIf { source is FileOperationSource.Local && source.file.exists() })

    private suspend fun reportMove(from: File, to: File) {
        if (from == to) return
        followUp("the file identity") { identities.onMoved(from.path, to.path) }
        moveObservers.report(from.path, to.path)
    }

    private suspend fun intoArchive(
        source: FileOperationSource,
        destination: OperationDestination.ArchiveDirectory,
        name: String,
        move: Boolean,
        meter: TransferMeter,
    ): OperationOutcome {
        refuseOverlap(source, destination, name)
        val originals = Originals()
        val staging = Files.createTempDirectory("clip_stage").toFile()
        try {
            val payload = (source as? FileOperationSource.Local)?.file
                ?: File(staging, name).also { materialize(source, it, TransferMeter()) }
            editArchive(destination.archive, pasteEdits(payload, destination.path, name, originals), meter)
        } finally {
            staging.deleteRecursively()
        }
        if (!move) return OperationOutcome(source, destinationName = name)
        currentCoroutineContext().ensureActive()
        deleteSource(source, originals)
        return movedOutcome(source, name)
    }

    private suspend fun materialize(
        source: FileOperationSource,
        target: File,
        meter: TransferMeter,
        originals: Originals = Originals(),
    ) = when (source) {
        is FileOperationSource.Local -> copyLocal(source.file, target, meter, originals)
        is FileOperationSource.Content -> transferFile(target, meter) {
            resolver.openInputStream(Uri.parse(source.uri)) ?: throw UserFacingException("파일을 열 수 없습니다")
        }
        is FileOperationSource.Archived -> archives.unpack(source.archive, source.path, source.password, target, meter)
    }

    private suspend fun copyLocal(root: File, target: File, meter: TransferMeter, originals: Originals) {
        val folders = mutableListOf<Pair<File, Long>>()
        root.walkTopDown().forEach { item ->
            val out = item.movedFrom(root, target)
            val asRead = originals.reading(item)
            if (item.isDirectory) {
                Files.createDirectories(out.toPath())
                folders += out to asRead.mtimeMs
            } else {
                transferFile(out, meter, asRead.mtimeMs) { item.inputStream() }
            }
        }
        folders.forEach { (out, millis) -> out.keepModified(millis) }
    }

    private fun pasteEdits(payload: File, targetDir: String, name: String, originals: Originals): List<ArchiveEdit> {
        val target = File(targetDir, name)
        return payload.walkTopDown().map { item ->
            originals.reading(item)
            val path = item.movedFrom(payload, target)
            if (item.isDirectory) ArchiveEdit.PasteFolder(path.invariantSeparatorsPath) else ArchiveEdit.Paste(path.parent.orEmpty(), path.name, item)
        }.toList()
    }

    suspend fun rename(file: File, newName: String): NameChange = renameParsed(file, parseEntryName(newName))

    suspend fun renameExactly(file: File, name: String): NameChange = renameParsed(file, parseExactName(name))

    private suspend fun renameParsed(file: File, parsed: ParsedName): NameChange = withContext(Dispatchers.IO) {
        when (parsed) {
            is ParsedName.Invalid -> NameChange.InvalidName(parsed.reason)
            is ParsedName.Valid -> renameInPlace(file, parsed.name)
        }
    }

    private suspend fun renameInPlace(file: File, name: String): NameChange {
        if (name == file.name) return NameChange.Done(file)
        val parent = file.absoluteFile.parentFile ?: return NameChange.Failed
        val target = File(parent, name)
        val caseOnly = name.equals(file.name, ignoreCase = true) && file.isSameAs(target)
        if (target.exists() && !caseOnly) return NameChange.AlreadyExists
        val renamed = if (caseOnly) renameThroughTemporary(file, target) else file.renameTo(target)
        if (!renamed) return NameChange.Failed
        reportMove(file, target)
        return NameChange.Done(target)
    }

    private fun renameThroughTemporary(file: File, target: File): Boolean {
        val temporary = File(target.parentFile, ".${UUID.randomUUID()}.renaming")
        if (!file.renameTo(temporary)) return false
        if (temporary.renameTo(target)) return true
        temporary.renameTo(file)
        return false
    }

    suspend fun claimName(parent: File, name: String): NameChange = withContext(Dispatchers.IO) {
        when (val parsed = parseEntryName(name)) {
            is ParsedName.Invalid -> NameChange.InvalidName(parsed.reason)
            is ParsedName.Valid -> File(parent, parsed.name).let { if (it.exists()) NameChange.AlreadyExists else NameChange.Done(it) }
        }
    }

    suspend fun claimZipName(parent: File, name: String): NameChange = claimName(parent, zipFileName(name))

    suspend fun createFolder(parent: File, name: String): NameChange = withContext(Dispatchers.IO) {
        when (val claim = claimName(parent, name)) {
            is NameChange.Done -> if (claim.file.mkdir()) claim else NameChange.Failed
            else -> claim
        }
    }

    suspend fun extract(archive: File, password: CharArray?, onProgress: (TransferProgress) -> Unit = {}): Result<ExtractedFolder> =
        withContext(Dispatchers.IO) { untrustedResult { extractBeside(archive, password, onProgress) }.withUserMessage() }

    private suspend fun extractBeside(archive: File, password: CharArray?, onProgress: (TransferProgress) -> Unit): ExtractedFolder {
        val parent = archive.absoluteFile.parentFile ?: throw UserFacingException("상위 폴더가 없습니다")
        sweepStalePartials(parent)
        return withPartial(parent) { staging ->
            val isWhole = archives.unpackAll(archive, password, staging, onProgress)
            val target = File(parent, nextFreeName(ArchiveFormats.stem(archive.name), caseInsensitiveNames(parent.list().orEmpty().asList()), folder = true))
            if (!staging.renameTo(target)) throw UserFacingException("${target.name} 폴더를 만들 수 없습니다")
            ExtractedFolder(target, isWhole)
        }
    }

    suspend fun inspect(source: FileOperationSource): SourceFacts = withContext(Dispatchers.IO) {
        when (source) {
            is FileOperationSource.Local -> if (source.file.isDirectory) {
                measureFolder(source.file)
            } else {
                SourceFacts.FileFacts(source.file.length(), source.file.lastModified().takeIf { it > 0L })
            }
            is FileOperationSource.Content -> SourceFacts.FileFacts(contentSize(Uri.parse(source.uri)), null)
            is FileOperationSource.Archived -> inspectArchived(source)
        }
    }

    private fun contentSize(uri: Uri): Long? = try {
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            val column = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (column >= 0 && cursor.moveToFirst() && !cursor.isNull(column)) cursor.getLong(column) else null
        }
    } catch (e: SecurityException) {
        null
    }

    private suspend fun inspectArchived(source: FileOperationSource.Archived): SourceFacts {
        val parent = source.path.substringBeforeLast('/', "")
        val entry = archives.list(source.archive, parent, source.password).entries.firstOrNull { it.path == source.path }
            ?: return SourceFacts.FileFacts(null, null)
        if (!entry.isDirectory) return SourceFacts.FileFacts(entry.size, null)
        return archivedFolder(source.archive, entry.path, source.password)
    }

    private suspend fun archivedFolder(archive: File, path: String, password: CharArray?): SourceFacts.FolderFacts {
        var total = SourceFacts.FolderFacts(0L, 0, 0, null)
        for (child in archives.list(archive, path, password).entries) {
            total = if (child.isDirectory) {
                val nested = archivedFolder(archive, child.path, password)
                total.copy(bytes = total.bytes + nested.bytes, files = total.files + nested.files, folders = total.folders + nested.folders + 1)
            } else {
                total.copy(bytes = total.bytes + child.size, files = total.files + 1)
            }
        }
        return total
    }

    private suspend fun existingNamesAt(destination: OperationDestination): Set<String> = when (destination) {
        is OperationDestination.Directory -> sweepStalePartials(destination.directory)
        is OperationDestination.ArchiveDirectory ->
            caseInsensitiveNames(archives.list(destination.archive, destination.path).entries.map { it.path.substringAfterLast('/') })
    }

    private suspend fun deleteSource(source: FileOperationSource, originals: Originals): List<File> {
        when (source) {
            is FileOperationSource.Local -> return originals.deleteUnchanged(source.file)
            is FileOperationSource.Content -> resolver.deleteWithConsent(Uri.parse(source.uri))
            is FileOperationSource.Archived -> editArchive(source.archive, listOf(ArchiveEdit.Delete(source.path)))
        }
        return emptyList()
    }

    private suspend fun editArchive(archive: File, edits: List<ArchiveEdit>, meter: TransferMeter = TransferMeter()) {
        archives.edit(archive, edits, meter).exceptionOrNull()?.let { throw it }
        followUp("the file identity") { identities.resolve(archive.path) }
    }

    suspend fun zip(sources: List<FileOperationSource>, target: File, onProgress: (TransferProgress) -> Unit = {}): Result<File> =
        withContext(Dispatchers.IO) { untrustedResult { writeZip(sources, target, onProgress) }.withUserMessage(ZIP_FAILED) }

    private suspend fun writeZip(sources: List<FileOperationSource>, target: File, onProgress: (TransferProgress) -> Unit): File {
        val parent = target.absoluteFile.parentFile ?: throw UserFacingException("상위 폴더가 없습니다")
        sweepStalePartials(parent)
        val staging = Files.createTempDirectory("clip_zip").toFile()
        try {
            val taken = caseInsensitiveNames(emptyList())
            val payloads = sources.mapIndexed { index, source ->
                val payload = (source as? FileOperationSource.Local)?.file
                    ?: File(File(staging, "$index").apply { mkdir() }, source.name).also { materialize(source, it, TransferMeter()) }
                nextFreeName(source.name, taken, folder = payload.isDirectory).also { taken += it } to payload
            }
            val files = payloads.flatMap { (_, payload) -> payload.walkTopDown().filter { it.isFile }.toList() }
            val meter = TransferMeter(files.sumOf { it.length() }, files.size, onProgress)
            val entries = payloads.flatMap { (name, payload) -> zipEntries(name, payload, meter) }
            return withPartial(parent) { partial ->
                ZipFormatHandler.write(partial, entries)
                landUnderFreeName(partial, target)
            }
        } finally {
            staging.deleteRecursively()
        }
    }

    private fun zipEntries(name: String, payload: File, meter: TransferMeter): List<WritableArchiveEntry> = payload.walkTopDown().map { file ->
        val path = if (file == payload) name else "$name/${file.relativeTo(payload).invariantSeparatorsPath}"
        if (file.isDirectory) {
            WritableArchiveEntry.Folder(path)
        } else {
            WritableArchiveEntry.Data(path, file.length(), meter) { file.inputStream() }
        }
    }.toList()

    protected open fun moveWithinVolume(from: File, to: File): Boolean = from.renameTo(to)

    protected open suspend fun verify(source: FileOperationSource, destination: File): Boolean {
        if (!destination.exists() || !destination.canRead()) return false
        return when (source) {
            is FileOperationSource.Local -> {
                if (source.file.isDirectory) return destination.isDirectory
                if (destination.length() != source.file.length()) return false
                crc32(source.file) == crc32(destination)
            }
            is FileOperationSource.Content -> true
            is FileOperationSource.Archived -> {
                if (destination.isDirectory) return true
                val expected = archives.checksum(source.archive, source.path, source.password)
                expected == null || expected == crc32(destination)
            }
        }
    }

    private suspend fun crc32(file: File): Long = file.inputStream().use { crc32Of(it) }
}

private inline fun outcomeOf(source: FileOperationSource, block: () -> OperationOutcome): OperationOutcome = try {
    block()
} catch (e: ConsentRequiredException) {
    throw e
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    OperationOutcome(source, error = userMessageOf(e))
}

private fun File.movedFrom(root: File, target: File): File = File(target, relativeTo(root).path)

private const val LEFT_BEHIND = "복사했지만 원래 위치에 남은 파일이 있습니다"
private const val ZIP_FAILED = "ZIP 파일을 만들지 못했습니다"

internal object NoOpMediaIdentityRepository : MediaIdentityRepository {
    override suspend fun resolve(path: String): String? = null

    override suspend fun onMoved(from: String, to: String) = Unit
}
