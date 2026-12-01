package com.doggy.clip_manager.core.model

import java.io.File

sealed interface FileOperationSource {
    val name: String

    data class Local(val file: File) : FileOperationSource {
        override val name: String get() = file.name
    }

    data class Content(val uri: String, override val name: String) : FileOperationSource

    data class Archived(val archive: File, val path: String, val password: CharArray? = null) : FileOperationSource {
        override val name: String get() = path.trimEnd('/').substringAfterLast('/')
    }
}
