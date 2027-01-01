package com.doggy.clip_manager.core.data.operation

import java.io.File
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

internal const val PARTIAL_SUFFIX = ".clip-partial"

private val partialName = Regex("""\.[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}""" + Regex.escape(PARTIAL_SUFFIX))

private val livePartials: MutableSet<File> = ConcurrentHashMap.newKeySet()

internal suspend fun <T> withPartial(parent: File, block: suspend (File) -> T): T {
    val partial = File(parent.canonicalFile, ".${UUID.randomUUID()}$PARTIAL_SUFFIX")
    livePartials += partial
    try {
        return block(partial)
    } finally {
        partial.deleteRecursively()
        livePartials -= partial
    }
}

internal fun sweepStalePartials(folder: File): Set<String> {
    val root = folder.canonicalFile
    val names = caseInsensitiveNames(folder.list().orEmpty().asList())
    names.filter { partialName.matches(it) && File(root, it) !in livePartials }.forEach { stale ->
        File(root, stale).deleteRecursively()
        names -= stale
    }
    return names
}

internal fun placesOf(staged: File, target: File): List<String> =
    staged.walkTopDown().filter { it.isFile }.map { target.resolve(it.relativeTo(staged)).path }.toList()

internal suspend fun land(staged: File, wanted: File, policy: ConflictPolicy, beforeMove: suspend (File) -> Unit): File? = when (policy) {
    ConflictPolicy.ASK, ConflictPolicy.SKIP -> wanted.takeIf { landAsNew(staged, it, beforeMove) }
    ConflictPolicy.AUTO_RENAME -> landUnderFreeName(staged, wanted, beforeMove)
    ConflictPolicy.REPLACE -> wanted.also {
        beforeMove(it)
        landReplacing(staged, it)
    }
}

internal suspend fun landUnderFreeName(staged: File, wanted: File, beforeMove: suspend (File) -> Unit = {}): File =
    numberedNames(wanted.name, folder = staged.isDirectory).map { File(wanted.parentFile, it) }.first { landAsNew(staged, it, beforeMove) }

private suspend fun landAsNew(staged: File, target: File, beforeMove: suspend (File) -> Unit): Boolean {
    if (target.exists()) return false
    beforeMove(target)
    return try {
        Files.move(staged.toPath(), target.toPath())
        true
    } catch (_: FileAlreadyExistsException) {
        false
    }
}

private fun landReplacing(staged: File, target: File) {
    if (staged.isDirectory && target.isDirectory) {
        staged.listFiles().orEmpty().forEach { landReplacing(it, File(target, it.name)) }
    } else {
        Files.move(staged.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}
