package com.doggy.clip_manager.feature.browser

import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind

internal fun operationSource(entry: FileEntry, archive: ArchiveLocation?): FileOperationSource =
    if (archive == null) {
        FileOperationSource.Local(entry.file)
    } else {
        FileOperationSource.Archived(archive.archive, entry.file.path.removePrefix(archive.archive.path).trim('/'), archive.password)
    }

private fun openRequestOf(entry: FileEntry, archive: ArchiveLocation?): OpenRequest? = when {
    entry.isDirectory -> null
    archive != null -> OpenRequest.File(operationSource(entry, archive))
    entry.isVideo -> OpenRequest.Video(entry.file.absolutePath)
    ViewerKind.of(entry.file.name) != ViewerKind.UNSUPPORTED -> OpenRequest.File(FileOperationSource.Local(entry.file))
    else -> null
}

internal fun openRequests(shown: List<FileEntry>, archive: ArchiveLocation?): Map<FileEntry, OpenRequest> =
    shown.mapNotNull { entry -> openRequestOf(entry, archive)?.let { entry to it } }.toMap()
