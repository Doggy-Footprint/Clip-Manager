package com.doggy.clip_manager.feature.cleanup

import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import java.io.File

private val ARCHIVE_SUFFIXES = listOf(".zip", ".7z", ".tar", ".tar.gz", ".tgz", ".tar.xz")

internal sealed interface Opening {
    data class InViewer(val request: OpenRequest) : Opening

    data object AsFolder : Opening

    data object InAnotherApp : Opening
}

internal fun openingOf(file: File): Opening = when {
    ViewerKind.of(file.name) == ViewerKind.VIDEO -> Opening.InViewer(OpenRequest.Video(file.path))
    ViewerKind.of(file.name) != ViewerKind.UNSUPPORTED -> Opening.InViewer(OpenRequest.File(FileOperationSource.Local(file)))
    ARCHIVE_SUFFIXES.any { file.name.endsWith(it, ignoreCase = true) } -> Opening.AsFolder
    else -> Opening.InAnotherApp
}

internal val OpenRequest.localFile: File?
    get() = when (this) {
        is OpenRequest.Video -> File(path)
        is OpenRequest.File -> (source as? FileOperationSource.Local)?.file
        is OpenRequest.Image -> null
    }
