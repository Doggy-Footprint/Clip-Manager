package com.doggy.clip_manager.feature.editor.engine

import android.content.Context
import java.io.File
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private const val PENDING_SUFFIX = ".clip-edit"

private val pendingName = Regex("""\.[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}""" + Regex.escape(PENDING_SUFFIX))

internal object PendingOutputs {
    private val live: MutableSet<String> = ConcurrentHashMap.newKeySet()

    suspend fun <T> use(context: Context, folder: File?, write: suspend (File) -> T): T {
        val pending = File(folder, ".${UUID.randomUUID()}$PENDING_SUFFIX")
        val record = File(journalOf(context), pending.name)
        live += pending.name
        try {
            record.parentFile?.mkdirs()
            record.writeText(pending.path)
            return write(pending)
        } finally {
            discard(pending, record)
            live -= pending.name
        }
    }

    fun discardLeftovers(context: Context) {
        journalOf(context).listFiles().orEmpty().filter { it.name !in live }.forEach { record ->
            val leftover = File(record.readText())
            if (pendingName.matches(leftover.name)) discard(leftover, record) else record.delete()
        }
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
