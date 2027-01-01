package com.doggy.clip_manager.core.data.operation

import com.doggy.clip_manager.core.model.FileStamp
import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes

internal class Originals {
    private val asRead = LinkedHashMap<File, FileStamp>()

    val files: List<File> get() = asRead.keys.filter { it.isFile }

    fun reading(item: File): FileStamp = item.stamp().also { asRead[item] = it }

    fun deleteUnchanged(root: File): List<File> {
        val deleted = mutableListOf<File>()
        Files.walkFileTree(root.toPath(), object : SimpleFileVisitor<Path>() {
            override fun visitFile(path: Path, attrs: BasicFileAttributes): FileVisitResult {
                val item = path.toFile()
                if (asRead[item] == item.stamp() && item.delete()) deleted += item
                return FileVisitResult.CONTINUE
            }

            override fun visitFileFailed(path: Path, exc: IOException): FileVisitResult = FileVisitResult.CONTINUE

            override fun postVisitDirectory(path: Path, exc: IOException?): FileVisitResult {
                val folder = path.toFile()
                if (folder in asRead) folder.delete()
                return FileVisitResult.CONTINUE
            }
        })
        return deleted
    }

    private fun File.stamp() = FileStamp(path, length(), lastModified())
}
