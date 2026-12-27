package com.doggy.clip_manager.core.database.model

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Junction
import androidx.room.Relation
import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.Votes

data class FileInfoRow(
    @ColumnInfo(name = "fingerprint") val fingerprint: String,
    @ColumnInfo(name = "favorite") val favorite: Boolean,
    @ColumnInfo(name = "alias") val alias: String?,
    @ColumnInfo(name = "likes") val likes: Int,
    @ColumnInfo(name = "dislikes") val dislikes: Int,
    @ColumnInfo(name = "cover_path") val coverPath: String?,
    @ColumnInfo(name = "group_id") val groupId: Long?,
    @Relation(
        parentColumn = "fingerprint",
        entityColumn = "id",
        associateBy = Junction(FileTagEntity::class, parentColumn = "fingerprint", entityColumn = "tag_id"),
    )
    val tags: List<TagEntity>,
    @Relation(
        parentColumn = "fingerprint",
        entityColumn = "id",
        associateBy = Junction(FileActorEntity::class, parentColumn = "fingerprint", entityColumn = "actor_id"),
    )
    val actors: List<ActorEntity>,
)

data class PathInfoRow(
    @ColumnInfo(name = "path") val path: String,
    @Embedded val info: FileInfoRow,
)

data class ArchivedInfoRow(
    @ColumnInfo(name = "archive_path") val archivePath: String,
    @ColumnInfo(name = "entry_path") val entryPath: String,
    @Embedded val info: FileInfoRow,
)

private val TAG_ORDER = compareByDescending<TagEntity> { it.starred }.thenBy { it.matchKey }.thenBy { it.gender }

fun FileInfoRow.asExternalModel() = FileInfo(
    fingerprint = fingerprint,
    favorite = favorite,
    alias = alias,
    votes = Votes(likes, dislikes),
    tags = tags.sortedWith(TAG_ORDER).map { it.asExternalModel() },
    actors = actors.sortedBy { it.matchKey }.map { it.asExternalModel() },
    coverPath = coverPath,
    groupId = groupId,
)
