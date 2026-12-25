package com.doggy.clip_manager.core.model

data class RecentPlayback(
    val path: String,
    val lastPositionMs: Long,
    val playedAtMs: Long,
    val fingerprint: String? = null,
)
