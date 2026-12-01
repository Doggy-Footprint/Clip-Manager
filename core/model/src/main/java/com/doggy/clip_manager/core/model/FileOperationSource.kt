package com.doggy.clip_manager.core.model

import java.io.File

/**
 * A file the app opens or operates on: on disk, behind a content URI, or inside an archive.
 *
 * [Content.uri] is an unparsed content URI string for the same reason as [ImageSource].
 */
sealed interface FileOperationSource {
    /** The file's own name, without the folder or archive that holds it. */
    val name: String

    data class Local(val file: File) : FileOperationSource {
        override val name: String get() = file.name
    }

    data class Content(val uri: String, override val name: String) : FileOperationSource

    data class Archived(val archive: File, val path: String, val password: CharArray? = null) : FileOperationSource {
        override val name: String get() = path.trimEnd('/').substringAfterLast('/')
    }
}
