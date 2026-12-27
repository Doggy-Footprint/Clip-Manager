package com.doggy.clip_manager.core.model

enum class VoteSide { LIKE, DISLIKE }

enum class VoteStep(val delta: Int) { PLUS_ONE(1), PLUS_TEN(10), MINUS_ONE(-1), MINUS_TEN(-10) }

data class Votes(val likes: Int = 0, val dislikes: Int = 0) {
    val score: Int get() = likes - dislikes
}

data class FileInfo(
    val fingerprint: String,
    val favorite: Boolean = false,
    val alias: String? = null,
    val votes: Votes = Votes(),
    val tags: List<Tag> = emptyList(),
    val actors: List<Actor> = emptyList(),
    val coverPath: String? = null,
    val groupId: Long? = null,
)

data class FileStamp(val path: String, val size: Long, val mtimeMs: Long)
