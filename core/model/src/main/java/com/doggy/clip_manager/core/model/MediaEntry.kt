package com.doggy.clip_manager.core.model

enum class MediaKind { VIDEO, AUDIO, IMAGE }

data class MediaEntry(
    val uri: String,
    val filePath: String?,
    val displayName: String,
    val kind: MediaKind,
    val bucketName: String?,
    val dateModifiedSeconds: Long,
    val durationMs: Long?,
)

data class MediaQuery(val kinds: Set<MediaKind>)
