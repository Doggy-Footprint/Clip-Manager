package com.doggy.clip_manager.core.database.model

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.doggy.clip_manager.core.model.Actor
import com.doggy.clip_manager.core.model.ActorUse
import com.doggy.clip_manager.core.model.LabelName

@Entity(tableName = "actor", indices = [Index(value = ["match_key"], unique = true)])
data class ActorEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "match_key") val matchKey: String,
) {
    companion object {
        fun of(name: LabelName) = ActorEntity(name = name.text, matchKey = name.matchKey)
    }
}

@Entity(
    tableName = "file_actor",
    primaryKeys = ["fingerprint", "actor_id"],
    indices = [Index(value = ["actor_id"])],
    foreignKeys = [ForeignKey(ActorEntity::class, parentColumns = ["id"], childColumns = ["actor_id"], onDelete = ForeignKey.CASCADE)],
)
data class FileActorEntity(
    @ColumnInfo(name = "fingerprint") val fingerprint: String,
    @ColumnInfo(name = "actor_id") val actorId: Long,
)

data class ActorUseRow(
    @Embedded val actor: ActorEntity,
    @ColumnInfo(name = "use_count") val useCount: Int,
)

fun ActorEntity.asExternalModel() = Actor(id, name)

fun ActorUseRow.asExternalModel() = ActorUse(actor.asExternalModel(), useCount)
