package com.doggy.clip_manager.core.database.model

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.doggy.clip_manager.core.model.LabelName
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.Tag
import com.doggy.clip_manager.core.model.TagGender
import com.doggy.clip_manager.core.model.TagUse
import com.doggy.clip_manager.core.model.keptGender

@Entity(tableName = "tag", indices = [Index(value = ["kind", "gender", "match_key"], unique = true)])
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "kind") val kind: MediaKind,
    @ColumnInfo(name = "gender") val gender: TagGender,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "match_key") val matchKey: String,
    @ColumnInfo(name = "starred") val starred: Boolean = false,
) {
    companion object {
        fun of(kind: MediaKind, gender: TagGender, name: LabelName, starred: Boolean = false) =
            TagEntity(kind = kind, gender = kind.keptGender(gender), name = name.text, matchKey = name.matchKey, starred = starred)
    }
}

@Entity(
    tableName = "file_tag",
    primaryKeys = ["fingerprint", "tag_id"],
    indices = [Index(value = ["tag_id"])],
    foreignKeys = [ForeignKey(TagEntity::class, parentColumns = ["id"], childColumns = ["tag_id"], onDelete = ForeignKey.CASCADE)],
)
data class FileTagEntity(
    @ColumnInfo(name = "fingerprint") val fingerprint: String,
    @ColumnInfo(name = "tag_id") val tagId: Long,
)

data class TagUseRow(
    @Embedded val tag: TagEntity,
    @ColumnInfo(name = "use_count") val useCount: Int,
)

fun TagEntity.asExternalModel() = Tag(id, kind, gender, name, starred)

fun TagUseRow.asExternalModel() = TagUse(tag.asExternalModel(), useCount)
