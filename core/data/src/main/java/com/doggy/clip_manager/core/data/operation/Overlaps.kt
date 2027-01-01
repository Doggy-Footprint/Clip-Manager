package com.doggy.clip_manager.core.data.operation

import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import java.nio.file.Files

private const val INTO_ITSELF = "폴더를 그 안으로 복사할 수 없습니다"
private const val OVER_ITS_HOLDER = "고른 항목이 들어 있는 폴더나 압축 파일은 덮어쓸 수 없습니다"

internal fun File.isSameAs(other: File): Boolean = exists() && other.exists() && Files.isSameFile(toPath(), other.toPath())

internal fun refuseOverlap(source: FileOperationSource, target: File) {
    val intoItself = source is FileOperationSource.Local && source.file.isDirectory && target.canonicalFile.startsWith(source.file.canonicalFile)
    if (intoItself) throw UserFacingException(INTO_ITSELF)
    val overItsHolder = when (source) {
        is FileOperationSource.Local ->
            target.isDirectory && generateSequence(source.file.canonicalFile.parentFile) { it.parentFile }.any { it.isSameAs(target) }
        is FileOperationSource.Archived -> source.archive.isSameAs(target)
        is FileOperationSource.Content -> false
    }
    if (overItsHolder) throw UserFacingException(OVER_ITS_HOLDER)
}

internal fun refuseOverlap(source: FileOperationSource, destination: OperationDestination.ArchiveDirectory, name: String) {
    val target = ArchivePaths.normalize("${destination.path}/$name")
    val withinOneArchive = source is FileOperationSource.Archived && source.archive.canonicalFile == destination.archive.canonicalFile
    val intoItself = when (source) {
        is FileOperationSource.Local -> destination.archive.canonicalFile.startsWith(source.file.canonicalFile)
        is FileOperationSource.Archived -> withinOneArchive && ArchivePaths.isUnder(target, source.path)
        is FileOperationSource.Content -> false
    }
    if (intoItself) throw UserFacingException(INTO_ITSELF)
    if (source is FileOperationSource.Archived && withinOneArchive && ArchivePaths.isUnder(source.path, target)) throw UserFacingException(OVER_ITS_HOLDER)
}
