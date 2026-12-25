package com.doggy.clip_manager.core.model

data class Favorite(val fingerprint: String, val kind: MediaKind)

data class Bookmark(
    val id: Long,
    val fingerprint: String,
    val kind: MediaKind,
    val position: Long,
    val name: String? = null,
)
