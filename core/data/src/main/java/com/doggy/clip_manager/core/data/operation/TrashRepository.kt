package com.doggy.clip_manager.core.data.operation

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.util.Log
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.data.repository.readRemovableVolumes
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.model.holding
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class TrashEntry(
    val id: String,
    val name: String,
    val originalParent: String,
    val archiveOrigin: String?,
    val deletedAtMillis: Long,
    val sizeBytes: Long? = null,
)

sealed interface TrashOutcome {
    val source: FileOperationSource

    data class Trashed(override val source: FileOperationSource, val entry: TrashEntry) : TrashOutcome

    data class Failed(override val source: FileOperationSource, val error: String) : TrashOutcome
}

private const val TAG = "TrashRepository"
const val TRASH_RETENTION_DAYS = 7
private val TRASH_MAX_AGE_MILLIS = TimeUnit.DAYS.toMillis(TRASH_RETENTION_DAYS.toLong())
internal const val TRASH_DIR_NAME = ".clip_trash"
private const val LEDGER_NAME = "metadata.json"
private const val EXPIRY_START_NAME = "expiry-start"
private const val LEDGER_UNREADABLE = "휴지통 목록을 읽지 못했습니다"
private const val TRASH_UNWRITABLE = "휴지통으로 옮길 수 없습니다. 저장소가 읽기 전용이거나 가득 찼습니다."
private const val DELETE_FAILED = "삭제하지 못했습니다"
private const val RESTORE_FAILED = "복원하지 못했습니다"
private const val EMPTY_FAILED = "휴지통을 비우지 못했습니다"
private const val NOT_IN_TRASH = "휴지통 항목을 찾을 수 없습니다"
private const val MAX_NAME_BYTES = 255
private const val LONGEST_EXTENSION = 16

private fun isPayloadName(name: String): Boolean = name == File(name).name && name !in setOf("", ".", "..") &&
    !name.startsWith(LEDGER_NAME, ignoreCase = true) && !name.startsWith(EXPIRY_START_NAME, ignoreCase = true)

private fun String.cutToBytes(limit: Int): String =
    generateSequence(this) { it.dropLast(if (it.last().isLowSurrogate()) 2 else 1) }.first { it.isEmpty() || it.toByteArray().size <= limit }

private inline fun <T> writingTrash(write: () -> T): T = try {
    write()
} catch (e: NoSuchFileException) {
    throw e
} catch (e: IOException) {
    throw UserFacingException(TRASH_UNWRITABLE, e)
}

@Singleton
class TrashRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val archives: ArchiveRepository,
    private val identities: MediaIdentityRepository = NoOpMediaIdentityRepository,
    private val clock: () -> Long,
) {
    private val resolver: ContentResolver get() = context.contentResolver

    private val ledgerLock = Mutex()

    private val internalTrash: File = File(Environment.getExternalStorageDirectory(), TRASH_DIR_NAME)

    private val folderForAppFiles: File get() = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

    private fun trashDirs(): List<File> = listOf(internalTrash) + readRemovableVolumes(context).map { File(it.root, TRASH_DIR_NAME) }

    private fun trashDirOf(source: FileOperationSource, volumes: List<StorageVolume>): File {
        val file = when (source) {
            is FileOperationSource.Local -> source.file
            is FileOperationSource.Archived -> source.archive
            is FileOperationSource.Content -> return internalTrash
        }
        return volumes.holding(file)?.let { File(it.root, TRASH_DIR_NAME) } ?: internalTrash
    }

    suspend fun list(): List<TrashEntry> = editLedger {
        expireLocked(clock())
        trashDirs().flatMap(::readLedger)
    }

    suspend fun withSizes(entries: List<TrashEntry>): List<TrashEntry> = withContext(Dispatchers.IO) {
        val trashDirs = trashDirs()
        entries.map { entry ->
            val payload = trashDirs.map { payloadOf(it, entry) }.firstOrNull { it.exists() }
            entry.copy(sizeBytes = payload?.let { if (it.isDirectory) measureFolder(it).bytes else it.length() })
        }
    }

    suspend fun delete(sources: List<FileOperationSource>): List<TrashOutcome> = withContext(Dispatchers.IO) {
        val now = clock()
        editLedger { expireLocked(now) }
        val volumes = readRemovableVolumes(context)
        sources.map { source -> editLedger { deleteOne(source, trashDirOf(source, volumes), now) } }
    }

    private suspend fun deleteOne(source: FileOperationSource, trashDir: File, now: Long): TrashOutcome {
        val ledger = try {
            readLedger(trashDir)
        } catch (e: IOException) {
            return TrashOutcome.Failed(source, userMessageOf(e, LEDGER_UNREADABLE))
        }
        val entry = TrashEntry(
            id = UUID.randomUUID().toString(),
            name = source.name,
            originalParent = when (source) {
                is FileOperationSource.Local -> source.file.parentFile?.absolutePath ?: ""
                is FileOperationSource.Content -> folderForAppFiles.absolutePath
                is FileOperationSource.Archived -> source.archive.absolutePath
            },
            archiveOrigin = (source as? FileOperationSource.Archived)?.archive?.absolutePath,
            deletedAtMillis = now,
        )
        val payload = payloadOf(trashDir, entry)
        val outcome = try {
            writingTrash { writeMetadata(trashDir, ledger + entry) { entry.deletedAtMillis } }
            try {
                if (source is FileOperationSource.Local) identities.onGone(listOf(source.file.path))
                moveToTrash(source, payload)
            } catch (e: Exception) {
                payload.deleteRecursively()
                writingTrash { writeMetadata(trashDir, ledger) { entry.deletedAtMillis } }
                throw e
            }
            TrashOutcome.Trashed(source, entry)
        } catch (e: ConsentRequiredException) {
            throw e
        } catch (e: Exception) {
            TrashOutcome.Failed(source, userMessageOf(e, DELETE_FAILED))
        }
        if (outcome is TrashOutcome.Trashed && source is FileOperationSource.Archived) identifyAgain(source.archive)
        return outcome
    }

    private suspend fun identifyAgain(edited: File) {
        untrustedResult { identities.resolve(edited.path) }.onFailure { Log.w(TAG, "an archive has no identity after an item was trashed", it) }
    }

    private suspend fun moveToTrash(source: FileOperationSource, payload: File) {
        when (source) {
            is FileOperationSource.Local -> if (!source.file.renameTo(payload)) {
                writingTrash { source.file.copyRecursively(payload, overwrite = true) }
                source.file.deleteRecursively()
            }
            is FileOperationSource.Content -> {
                val uri = Uri.parse(source.uri)
                val input = resolver.openInputStream(uri) ?: throw UserFacingException("URI를 열 수 없습니다")
                input.use { from -> writingTrash { payload.outputStream().use { from.copyTo(it) } } }
                resolver.deleteWithConsent(uri)
            }
            is FileOperationSource.Archived -> {
                archives.unpack(source.archive, source.path, source.password, payload, TransferMeter())
                withContext(NonCancellable) { archives.edit(source.archive, listOf(ArchiveEdit.Delete(source.path))) }.getOrThrow()
            }
        }
    }

    suspend fun restore(id: String): Result<File> = restore(setOf(id)).first()

    suspend fun restore(ids: Set<String>): List<Result<File>> = editLedger {
        val restored = takeOut(ids, RESTORE_FAILED, ::putBack)
        restored + List(ids.size - restored.size) { Result.failure(UserFacingException(NOT_IN_TRASH)) }
    }

    suspend fun deleteForever(ids: Set<String>): Result<Int> = editLedger {
        val results = removeForever(ids)
        val deleted = results.count { it.isSuccess }
        val failure = results.firstNotNullOfOrNull { it.exceptionOrNull() }
        if (deleted == 0 && failure != null) Result.failure(failure) else Result.success(deleted)
    }

    private fun <T> takeOut(ids: Set<String>, fallback: String, take: (File, TrashEntry) -> T): List<Result<T>> {
        val ledgers = try {
            trashDirs().associateWith { readLedger(it) }
        } catch (e: IOException) {
            return ids.map { Result.failure(e) }
        }
        return ledgers.flatMap { (trashDir, ledger) ->
            val results = ledger.filter { it.id in ids }.associateWith { untrustedResult { take(payloadOf(trashDir, it), it) } }
            val gone = results.filterValues { it.isSuccess }.keys
            val written = untrustedResult { if (gone.isNotEmpty()) writeMetadata(trashDir, ledger - gone) }
            results.values.map { result -> result.mapCatching { value -> value.also { written.getOrThrow() } }.withUserMessage(fallback) }
        }
    }

    private fun putBack(payload: File, entry: TrashEntry): File {
        if (!payload.exists()) throw UserFacingException("복원할 파일이 없습니다")
        val destDir = if (entry.archiveOrigin != null) File(entry.archiveOrigin).parentFile else File(entry.originalParent)
        if (destDir == null) throw UserFacingException("복원 대상 폴더를 확인할 수 없습니다")
        if (!mayRestoreInto(destDir, payload.parentFile)) throw UserFacingException("이 폴더로는 복원할 수 없습니다")
        destDir.mkdirs()
        val target = File(destDir, restoreName(onDiskName(entry.name), destDir))
        if (!payload.renameTo(target)) {
            payload.copyRecursively(target, overwrite = false)
            payload.deleteRecursively()
        }
        return target
    }

    private fun mayRestoreInto(destDir: File, trashDir: File?): Boolean {
        val target = destDir.canonicalFile
        if (trashDir != internalTrash) return trashDir?.parentFile?.let { target.startsWith(it.canonicalFile) } ?: false
        return listOf(Environment.getDataDirectory(), context.dataDir).none { target.startsWith(it.canonicalFile) }
    }

    private fun restoreName(name: String, destDir: File): String {
        if (!File(destDir, name).exists()) return name
        val dot = name.lastIndexOf('.').takeIf { it > 0 && name.length - it <= LONGEST_EXTENSION } ?: name.length
        val (base, ext) = name.take(dot) to name.drop(dot)
        return generateSequence(1) { it + 1 }
            .map { if (it == 1) "_restore$ext" else "_restore$it$ext" }
            .map { ending -> base.cutToBytes(MAX_NAME_BYTES - ending.toByteArray().size) + ending }
            .first { !File(destDir, it).exists() }
    }

    private fun removeForever(ids: Set<String>): List<Result<Unit>> =
        takeOut(ids, DELETE_FAILED) { payload, _ -> if (!payload.deleteRecursively()) throw UserFacingException(DELETE_FAILED) }

    suspend fun empty(listed: Set<String>): Result<Unit> = editLedger {
        runCatching {
            val trashDirs = trashDirs().filter { it.isDirectory }
            val listsEverything = trashDirs.flatMap(::readLedger).all { it.id in listed }
            if (listsEverything) trashDirs.forEach(::wipe) else removeForever(listed).forEach { it.getOrThrow() }
        }.withUserMessage(EMPTY_FAILED)
    }

    private fun wipe(trashDir: File) {
        trashDir.listFiles()?.forEach { file -> if (file != metadataFileOf(trashDir)) file.deleteRecursively() }
        writeMetadata(trashDir, emptyList())
    }

    suspend fun expire(): Int = editLedger { expireLocked(clock()) }

    private fun expireLocked(now: Long): Int {
        return trashDirs().sumOf { trashDir ->
            try {
                expireIn(trashDir, now)
            } catch (e: IOException) {
                0
            }
        }
    }

    private fun expireIn(trashDir: File, now: Long): Int {
        val metadata = readLedger(trashDir)
        if (metadata.isEmpty()) return 0
        val expiryStart = expiryStartOf(trashDir) { now }
        val expired = metadata.filter { now - maxOf(it.deletedAtMillis, expiryStart) >= TRASH_MAX_AGE_MILLIS }
        if (expired.isEmpty()) return 0
        writeMetadata(trashDir, metadata - expired.toSet())
        expired.forEach { payloadOf(trashDir, it).deleteRecursively() }
        return expired.size
    }

    private suspend fun <T> editLedger(edit: suspend () -> T): T = withContext(Dispatchers.IO) { ledgerLock.withLock { edit() } }

    private fun payloadOf(trashDir: File, entry: TrashEntry): File {
        val payload = File(trashDir, entry.id)
        val legacy = File(trashDir, "${entry.id}_${onDiskName(entry.name)}")
        return if (!payload.exists() && legacy.exists()) legacy else payload
    }

    private fun metadataFileOf(trashDir: File): File = File(trashDir, LEDGER_NAME)

    private fun expiryStartOf(trashDir: File, now: () -> Long): Long {
        val marker = File(trashDir, EXPIRY_START_NAME)
        marker.takeIf { it.isFile }?.readText()?.toLongOrNull()?.let { return it }
        return now().also { replaceAtomically(marker, it.toString()) }
    }

    private fun replaceAtomically(target: File, text: String) {
        val tempFile = Files.createTempFile(target.toPath().parent, target.name, ".tmp").toFile()
        try {
            tempFile.writeText(text)
            if (!tempFile.renameTo(target)) tempFile.copyTo(target, overwrite = true)
        } finally {
            tempFile.delete()
        }
    }

    private fun readLedger(trashDir: File): List<TrashEntry> {
        val ledger = metadataFileOf(trashDir)
        if (!ledger.exists()) return emptyList()
        return try {
            val rows = rowsIn(ledger.readText(), fallbackParentOf(trashDir))
            if (null in rows) mendLedger(trashDir, rows.filterNotNull()) else rows.filterNotNull()
        } catch (e: IOException) {
            throw UserFacingException(LEDGER_UNREADABLE, e)
        }
    }

    private fun rowsIn(text: String, fallbackParent: String): List<TrashEntry?> = try {
        val rows = JSONArray(text)
        (0 until rows.length()).map { index -> rows.optJSONObject(index)?.let { entryIn(it, fallbackParent) } }
    } catch (e: JSONException) {
        listOf(null)
    }

    private fun entryIn(row: JSONObject, fallbackParent: String): TrashEntry? = try {
        TrashEntry(
            id = row.getString("id").also { if (!isPayloadName(it)) return null },
            name = row.getString("name"),
            originalParent = row.getString("originalParent").ifEmpty { fallbackParent },
            archiveOrigin = row.optString("archiveOrigin", "").ifEmpty { null },
            deletedAtMillis = row.getLong("deletedAtMillis"),
        )
    } catch (e: JSONException) {
        null
    }

    private fun fallbackParentOf(trashDir: File): String =
        if (trashDir == internalTrash) folderForAppFiles.absolutePath else File(trashDir.parentFile, Environment.DIRECTORY_DOWNLOADS).absolutePath

    private fun mendLedger(trashDir: File, intact: List<TrashEntry>): List<TrashEntry> {
        keepBrokenLedger(trashDir)
        val listed = intact.mapTo(HashSet()) { payloadOf(trashDir, it) }
        val unlisted = trashDir.listFiles().orEmpty()
            .filter { it !in listed && isPayloadName(it.name) }
            .map { TrashEntry(it.name, it.name, fallbackParentOf(trashDir), archiveOrigin = null, deletedAtMillis = clock()) }
        return (intact + unlisted).also { writeMetadata(trashDir, it) }
    }

    private fun keepBrokenLedger(trashDir: File) {
        val kept = File(trashDir, "$LEDGER_NAME.broken-${UUID.randomUUID()}")
        try {
            metadataFileOf(trashDir).copyTo(kept)
        } catch (e: IOException) {
            kept.delete()
            throw e
        }
    }

    private fun writeMetadata(trashDir: File, entries: List<TrashEntry>, now: () -> Long = clock) {
        trashDir.mkdirs()
        val array = JSONArray()
        for (entry in entries) {
            array.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("name", entry.name)
                    .put("originalParent", entry.originalParent)
                    .put("archiveOrigin", entry.archiveOrigin ?: "")
                    .put("deletedAtMillis", entry.deletedAtMillis),
            )
        }
        expiryStartOf(trashDir, now)
        replaceAtomically(metadataFileOf(trashDir), array.toString())
    }
}
