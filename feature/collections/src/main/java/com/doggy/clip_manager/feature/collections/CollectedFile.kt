package com.doggy.clip_manager.feature.collections

import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import java.io.File

internal data class CollectedFile(
    val file: File,
    val location: String,
    val sizeBytes: Long,
    val modifiedMillis: Long,
    val isArchive: Boolean = false,
) {
    val source = FileOperationSource.Local(file)
    val kind = ViewerKind.of(file.name)
    val request: OpenRequest? = when (kind) {
        ViewerKind.UNSUPPORTED -> null
        ViewerKind.VIDEO -> OpenRequest.Video(file.path)
        else -> OpenRequest.File(source)
    }
}

internal data class FileGroup(val age: FileAge?, val files: List<CollectedFile>)

internal sealed interface Contents {
    data object Loading : Contents

    data object Failed : Contents

    data class Found(val groups: List<FileGroup>) : Contents {
        val files: List<CollectedFile> = groups.flatMap { it.files }
    }
}

internal data class Shelf(val collection: FileCollection, val contents: Contents) {
    val files: List<CollectedFile> get() = (contents as? Contents.Found)?.files.orEmpty()
}
