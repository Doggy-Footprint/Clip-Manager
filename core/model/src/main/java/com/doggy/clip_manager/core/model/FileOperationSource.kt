package com.doggy.clip_manager.core.model

import java.io.File

/**
 * A file the app opens or operates on: on disk, behind a content URI, or inside an archive.
 *
 * [Content.uri] is an unparsed content URI string for the same reason as [ImageSource].
 */
sealed interface FileOperationSource {
    data class Local(val file: File) : FileOperationSource
    data class Content(val uri: String, val name: String) : FileOperationSource
    data class Archived(val archive: File, val path: String, val password: CharArray? = null) : FileOperationSource
}
