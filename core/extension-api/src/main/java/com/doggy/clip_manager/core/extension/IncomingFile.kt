package com.doggy.clip_manager.core.extension

import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import java.io.File

sealed interface Incoming {
    data class View(val request: OpenRequest) : Incoming

    data class Browse(val archive: FileOperationSource) : Incoming
}

data class IncomingFile(
    val uri: String,
    val name: String,
    val mimeType: String?,
    val readablePath: String?,
) {
    fun route(): Incoming? {
        val kind = mimeType?.let(::kindOfMimeType) ?: ViewerKind.of(name).takeIf { it != ViewerKind.UNSUPPORTED }
        val path = readablePath
        return when {
            kind == ViewerKind.VIDEO && path != null -> Incoming.View(OpenRequest.Video(path))
            kind != null -> Incoming.View(OpenRequest.File(source(kind.extensions)))
            mimeType?.lowercase() in ZIP_MIME_TYPES || extensionOf(name) in ZIP_EXTENSIONS -> Incoming.Browse(source(ZIP_EXTENSIONS))
            else -> null
        }
    }

    private fun source(extensions: Set<String>): FileOperationSource {
        val path = readablePath
        if (path != null && extensionOf(path) in extensions) return FileOperationSource.Local(File(path))
        if (extensionOf(name) in extensions) return FileOperationSource.Content(uri, name)
        val subtype = mimeType?.substringAfter('/')?.lowercase()
        return FileOperationSource.Content(uri, "$name.${subtype?.takeIf { it in extensions } ?: extensions.first()}")
    }

    companion object {
        val MIME_TYPES: Map<String, ViewerKind> = mapOf(
            "video/*" to ViewerKind.VIDEO,
            "audio/*" to ViewerKind.AUDIO,
            "image/*" to ViewerKind.IMAGE,
            "text/*" to ViewerKind.TEXT,
            "application/pdf" to ViewerKind.PDF,
            "application/x-cbz" to ViewerKind.CBZ,
            "application/vnd.comicbook+zip" to ViewerKind.CBZ,
        )

        val ZIP_MIME_TYPES: Set<String> = setOf("application/zip", "application/x-zip-compressed")

        private val ZIP_EXTENSIONS = setOf("zip")

        private fun extensionOf(name: String): String = name.substringAfterLast('.', "").lowercase()

        private fun kindOfMimeType(mimeType: String): ViewerKind? {
            val type = mimeType.lowercase()
            return MIME_TYPES[type] ?: MIME_TYPES["${type.substringBefore('/')}/*"]
        }
    }
}
