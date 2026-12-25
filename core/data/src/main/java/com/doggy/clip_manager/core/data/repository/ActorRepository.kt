package com.doggy.clip_manager.core.data.repository

import com.doggy.clip_manager.core.database.dao.ActorDao
import com.doggy.clip_manager.core.database.model.ActorEntity
import com.doggy.clip_manager.core.database.model.asExternalModel
import com.doggy.clip_manager.core.model.Actor
import com.doggy.clip_manager.core.model.ActorUse
import com.doggy.clip_manager.core.model.LabelName
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

interface ActorRepository {
    fun observeActors(): Flow<List<ActorUse>>

    suspend fun create(name: LabelName): Actor

    suspend fun rename(id: Long, name: LabelName)

    suspend fun delete(id: Long)

    suspend fun attach(fingerprints: Collection<String>, actorIds: Collection<Long>)

    suspend fun detach(fingerprints: Collection<String>, actorIds: Collection<Long>)
}

internal class OfflineActorRepository @Inject constructor(private val dao: ActorDao) : ActorRepository {
    override fun observeActors(): Flow<List<ActorUse>> = dao.observe().map { rows -> rows.map { it.asExternalModel() } }

    override suspend fun create(name: LabelName): Actor = dao.findOrCreate(ActorEntity.of(name)).asExternalModel()

    override suspend fun rename(id: Long, name: LabelName) = dao.rename(id, name.text, name.matchKey)

    override suspend fun delete(id: Long) = dao.delete(id)

    override suspend fun attach(fingerprints: Collection<String>, actorIds: Collection<Long>) = dao.attach(fingerprints, actorIds)

    override suspend fun detach(fingerprints: Collection<String>, actorIds: Collection<Long>) = dao.detach(fingerprints, actorIds)
}
