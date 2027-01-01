package com.doggy.clip_manager.feature.editor.engine

import android.content.Context
import java.io.File
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private const val PENDING_SUFFIX = ".clip-edit"

private const val WORK_FOLDER_PREFIX = "editor_job_"

private val pendingName = Regex("""\.[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}""" + Regex.escape(PENDING_SUFFIX))

internal object PendingOutputs {
    private val live: MutableSet<String> = ConcurrentHashMap.newKeySet()

    suspend fun <T> use(context: Context, folder: File?, write: suspend (pending: File, workFolder: File) -> T): T {
        val id = UUID.randomUUID().toString()
        val pending = File(folder, ".$id$PENDING_SUFFIX")
        val record = File(journalOf(context), pending.name)
        val workFolder = File(context.cacheDir, WORK_FOLDER_PREFIX + id)
        live += listOf(pending.name, workFolder.name)
        try {
            record.parentFile?.mkdirs()
            record.writeText(pending.path)
            workFolder.mkdirs()
            return write(pending, workFolder)
        } finally {
            discard(pending, record)
            workFolder.deleteRecursively()
            live -= setOf(pending.name, workFolder.name)
        }
    }

    fun discardLeftovers(context: Context) {
        journalOf(context).listFiles().orEmpty().filter { it.name !in live }.forEach { record ->
            val leftover = File(record.readText())
            if (pendingName.matches(leftover.name)) discard(leftover, record) else record.delete()
        }
        context.cacheDir.listFiles().orEmpty().filter { it.name.startsWith(WORK_FOLDER_PREFIX) && it.name !in live }.forEach { it.deleteRecursively() }
    }

    private fun discard(pending: File, record: File) {
        pending.delete()
        if (!pending.exists() && pending.parentFile?.isDirectory == true) record.delete()
    }

    private fun journalOf(context: Context) = File(context.noBackupFilesDir, "pending-edits")
}

internal tailrec fun saveAsNewFile(finished: File, nextFreeFile: () -> File): File {
    val target = nextFreeFile()
    val saved = try {
        Files.move(finished.toPath(), target.toPath())
        true
    } catch (_: FileAlreadyExistsException) {
        false
    }
    return if (saved) target else saveAsNewFile(finished, nextFreeFile)
}
