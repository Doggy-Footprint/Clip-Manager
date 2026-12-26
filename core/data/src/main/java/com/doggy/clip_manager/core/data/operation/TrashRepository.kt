package com.doggy.clip_manager.core.data.operation

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Environment
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.data.repository.readRemovableVolumes
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.model.holding
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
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
)

sealed interface TrashOutcome {
    val source: FileOperationSource

    data class Trashed(override val source: FileOperationSource, val entry: TrashEntry) : TrashOutcome

    data class Failed(override val source: FileOperationSource, val error: String) : TrashOutcome
}

const val TRASH_RETENTION_DAYS = 7
private val TRASH_MAX_AGE_MILLIS = TimeUnit.DAYS.toMillis(TRASH_RETENTION_DAYS.toLong())
internal const val TRASH_DIR_NAME = ".clip_trash"
private const val EXPIRY_START_NAME = "expiry-start"
private const val TRASH_UNWRITABLE = "휴지통으로 옮길 수 없습니다. 저장소가 읽기 전용이거나 가득 찼습니다."
private const val DELETE_FAILED = "삭제하지 못했습니다"
private const val RESTORE_FAILED = "복원하지 못했습니다"
private const val EMPTY_FAILED = "휴지통을 비우지 못했습니다"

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
        trashDirs().flatMap(::readMetadata)
    }

    suspend fun delete(sources: List<FileOperationSource>): List<TrashOutcome> = withContext(Dispatchers.IO) {
        val now = clock()
        editLedger { expireLocked(now) }
        val volumes = readRemovableVolumes(context)
        sources.map { source -> editLedger { deleteOne(source, trashDirOf(source, volumes), now) } }
    }

    private suspend fun deleteOne(source: FileOperationSource, trashDir: File, now: Long): TrashOutcome {
        val ledger = readMetadata(trashDir)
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
        return try {
            writingTrash { writeMetadata(trashDir, ledger + entry) { entry.deletedAtMillis } }
            try {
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
                val editResult = archives.edit(source.archive, listOf(ArchiveEdit.Delete(source.path)))
                editResult.exceptionOrNull()?.let { throw it }
                identities.resolve(source.archive.path)
            }
        }
    }

    suspend fun restore(id: String): Result<File> = editLedger {
        runCatching {
            val (trashDir, metadata) = trashDirs().map { it to readMetadata(it).toMutableList() }
                .firstOrNull { (_, entries) -> entries.any { it.id == id } }
                ?: throw UserFacingException("휴지통 항목을 찾을 수 없습니다")
            val entry = metadata.first { it.id == id }
            val payload = payloadOf(trashDir, entry)
            if (!payload.exists()) throw UserFacingException("복원할 파일이 없습니다")
            val destDir = if (entry.archiveOrigin != null) File(entry.archiveOrigin).parentFile else File(entry.originalParent)
            if (destDir == null) throw UserFacingException("복원 대상 폴더를 확인할 수 없습니다")
            destDir.mkdirs()
            val name = restoreName(onDiskName(entry.name), destDir)
            val target = File(destDir, name)
            if (!payload.renameTo(target)) {
                payload.copyRecursively(target, overwrite = false)
                payload.deleteRecursively()
            }
            metadata.remove(entry)
            writeMetadata(trashDir, metadata)
            target
        }.withUserMessage(RESTORE_FAILED)
    }

    private fun restoreName(name: String, destDir: File): String {
        if (!File(destDir, name).exists()) return name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var candidate = "${base}_restore$ext"
        var index = 2
        while (File(destDir, candidate).exists()) {
            candidate = "${base}_restore$index$ext"
            index++
        }
        return candidate
    }

    suspend fun empty(): Result<Unit> = editLedger {
        runCatching {
            trashDirs().filter { it.isDirectory }.forEach { trashDir ->
                trashDir.listFiles()?.forEach { file -> if (file != metadataFileOf(trashDir)) file.deleteRecursively() }
                writeMetadata(trashDir, emptyList())
            }
        }.withUserMessage(EMPTY_FAILED)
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
        val metadata = readMetadata(trashDir).toMutableList()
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

    private fun metadataFileOf(trashDir: File): File = File(trashDir, "metadata.json")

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

    private fun readMetadata(trashDir: File): List<TrashEntry> {
        val metadataFile = metadataFileOf(trashDir)
        if (!metadataFile.exists()) return emptyList()
        val array = try {
            JSONArray(metadataFile.readText())
        } catch (e: Exception) {
            return emptyList()
        }
        return (0 until array.length()).map { index ->
            val obj = array.getJSONObject(index)
            TrashEntry(
                id = obj.getString("id"),
                name = obj.getString("name"),
                originalParent = obj.getString("originalParent").ifEmpty { folderForAppFiles.absolutePath },
                archiveOrigin = obj.optString("archiveOrigin", "").ifEmpty { null },
                deletedAtMillis = obj.getLong("deletedAtMillis"),
            )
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
