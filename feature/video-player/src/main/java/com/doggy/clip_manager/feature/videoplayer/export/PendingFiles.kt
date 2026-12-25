package com.doggy.clip_manager.feature.videoplayer.export

import android.content.Context
import com.doggy.clip_manager.core.data.operation.nextFreeName
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.util.TreeSet
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

private const val PENDING_SUFFIX = ".clip-export"

private val pendingName = Regex("""\.[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}""" + Regex.escape(PENDING_SUFFIX))

@Singleton
internal class PendingFiles @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val journal by lazy { File(context.noBackupFilesDir, "pending-exports") }
    private val live: MutableSet<String> = ConcurrentHashMap.newKeySet()

    fun <T> use(folder: File, block: (File) -> T): T {
        val pending = File(folder, ".${UUID.randomUUID()}$PENDING_SUFFIX")
        live += pending.name
        try {
            journal.mkdirs()
            recordOf(pending).writeText(pending.path)
            return block(pending)
        } finally {
            discard(pending)
            live -= pending.name
        }
    }

    fun discardLeftovers() {
        journal.listFiles().orEmpty().filter { it.name !in live }.forEach { record ->
            val leftover = File(record.readText())
            if (pendingName.matches(leftover.name)) discard(leftover) else record.delete()
        }
    }

    private fun discard(pending: File) {
        pending.delete()
        if (!pending.exists() && pending.parentFile?.isDirectory == true) recordOf(pending).delete()
    }

    private fun recordOf(pending: File) = File(journal, pending.name)
}

internal fun namesIn(folder: File): MutableSet<String> = folder.list().orEmpty().toCollection(TreeSet(String.CASE_INSENSITIVE_ORDER))

internal fun saveUnderFreeName(
    finished: File,
    folder: File,
    name: String,
    skipIfTaken: Boolean,
    taken: MutableSet<String> = namesIn(folder),
): File? {
    while (!skipIfTaken || name !in taken) {
        val target = File(folder, nextFreeName(name, taken))
        try {
            Files.move(finished.toPath(), target.toPath())
            return target
        } catch (_: FileAlreadyExistsException) {
            taken += target.name
        }
    }
    return null
}
