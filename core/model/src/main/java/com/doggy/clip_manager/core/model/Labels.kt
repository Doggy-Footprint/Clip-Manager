package com.doggy.clip_manager.core.model

enum class TagGender { NONE, FEMALE, MALE }

fun MediaKind.keptGender(gender: TagGender): TagGender = if (this == MediaKind.IMAGE) gender else TagGender.NONE

data class Tag(val id: Long, val kind: MediaKind, val gender: TagGender, val name: String, val starred: Boolean)

data class TagUse(val tag: Tag, val useCount: Int)

data class Actor(val id: Long, val name: String)

data class ActorUse(val actor: Actor, val useCount: Int)
