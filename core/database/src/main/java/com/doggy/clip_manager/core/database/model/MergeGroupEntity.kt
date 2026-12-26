package com.doggy.clip_manager.core.database.model

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MergeGroup

@Entity(tableName = "merge_group")
data class MergeGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "kind") val kind: MediaKind,
)

@Entity(
    tableName = "merge_member",
    indices = [Index(value = ["group_id"])],
    foreignKeys = [ForeignKey(MergeGroupEntity::class, parentColumns = ["id"], childColumns = ["group_id"], onDelete = ForeignKey.CASCADE)],
)
data class MergeMemberEntity(
    @PrimaryKey val fingerprint: String,
    @ColumnInfo(name = "group_id") val groupId: Long,
    @ColumnInfo(name = "position") val position: Int,
)

data class MergeGroupRow(
    @Embedded val group: MergeGroupEntity,
    @Relation(parentColumn = "id", entityColumn = "group_id") val members: List<MergeMemberEntity>,
)

fun MergeGroupRow.asExternalModel() =
    MergeGroup(group.id, group.kind, members.sortedWith(compareBy({ it.position }, { it.fingerprint })).map { it.fingerprint })
