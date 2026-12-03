package com.doggy.clip_manager.core.data.operation

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes

sealed interface SourceFacts {
    data class FileFacts(val bytes: Long?, val modifiedMillis: Long?) : SourceFacts

    data class FolderFacts(val bytes: Long, val files: Int, val folders: Int, val modifiedMillis: Long?) : SourceFacts
}

val SourceFacts.knownBytes: Long
    get() = when (this) {
        is SourceFacts.FileFacts -> bytes ?: 0L
        is SourceFacts.FolderFacts -> bytes
    }

val SourceFacts.fileCount: Int
    get() = when (this) {
        is SourceFacts.FileFacts -> 1
        is SourceFacts.FolderFacts -> files
    }

internal suspend fun measureFolder(dir: File): SourceFacts.FolderFacts {
    val context = currentCoroutineContext()
    val root = dir.toPath()
    var bytes = 0L
    var files = 0
    var folders = 0
    Files.walkFileTree(root, object : SimpleFileVisitor<Path>() {
        override fun preVisitDirectory(path: Path, attrs: BasicFileAttributes): FileVisitResult {
            context.ensureActive()
            if (path != root) folders++
            return FileVisitResult.CONTINUE
        }

        override fun visitFile(path: Path, attrs: BasicFileAttributes): FileVisitResult {
            context.ensureActive()
            files++
            bytes += attrs.size()
            return FileVisitResult.CONTINUE
        }

        override fun visitFileFailed(path: Path, exc: IOException): FileVisitResult = FileVisitResult.CONTINUE

        override fun postVisitDirectory(path: Path, exc: IOException?): FileVisitResult = FileVisitResult.CONTINUE
    })
    return SourceFacts.FolderFacts(bytes, files, folders, dir.lastModified().takeIf { it > 0L })
}
