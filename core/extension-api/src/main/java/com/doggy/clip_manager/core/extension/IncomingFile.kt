package com.doggy.clip_manager.core.extension

import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import java.io.File

data class IncomingFile(
    val uri: String,
    val name: String,
    val mimeType: String?,
    val readablePath: String?,
) {
    fun openRequest(): OpenRequest? {
        val kind = mimeType?.let(::kindOfMimeType) ?: ViewerKind.of(name).takeIf { it != ViewerKind.UNSUPPORTED } ?: return null
        val path = readablePath
        return when {
            path != null && kind == ViewerKind.VIDEO -> OpenRequest.Video(path)
            path != null && ViewerKind.of(path) == kind -> OpenRequest.File(FileOperationSource.Local(File(path)))
            else -> OpenRequest.File(FileOperationSource.Content(uri, nameOf(kind)))
        }
    }

    private fun nameOf(kind: ViewerKind): String {
        if (ViewerKind.of(name) == kind) return name
        val subtype = mimeType?.substringAfter('/')?.lowercase()
        return "$name.${subtype?.takeIf { it in kind.extensions } ?: kind.extensions.first()}"
    }

    companion object {
        val MIME_TYPES: Map<String, ViewerKind> = mapOf(
            "video/*" to ViewerKind.VIDEO,
            "audio/*" to ViewerKind.AUDIO,
            "image/*" to ViewerKind.IMAGE,
            "text/*" to ViewerKind.TEXT,
            "application/pdf" to ViewerKind.PDF,
            "application/zip" to ViewerKind.CBZ,
            "application/x-cbz" to ViewerKind.CBZ,
            "application/vnd.comicbook+zip" to ViewerKind.CBZ,
        )

        private fun kindOfMimeType(mimeType: String): ViewerKind? {
            val type = mimeType.lowercase()
            return MIME_TYPES[type] ?: MIME_TYPES["${type.substringBefore('/')}/*"]
        }
    }
}
