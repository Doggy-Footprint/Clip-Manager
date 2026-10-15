package com.doggy.clip_manager.core.model

data class Favorite(val fingerprint: String, val kind: MediaKind)

/** [position] is in the unit natural to [kind] (milliseconds for time-based media). */
data class Bookmark(val id: Long, val fingerprint: String, val kind: MediaKind, val position: Long)
