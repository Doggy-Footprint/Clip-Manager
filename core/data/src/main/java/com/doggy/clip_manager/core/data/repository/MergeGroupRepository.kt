package com.doggy.clip_manager.core.data.repository

import com.doggy.clip_manager.core.database.dao.MergeGroupDao
import com.doggy.clip_manager.core.database.model.asExternalModel
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MergeGroup
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

interface MergeGroupRepository {
    fun observeGroups(): Flow<List<MergeGroup>>

    suspend fun setGroup(kind: MediaKind, fingerprints: List<String>, replacing: Long? = null): Long?

    suspend fun dissolve(id: Long)
}

internal class OfflineMergeGroupRepository @Inject constructor(private val dao: MergeGroupDao) : MergeGroupRepository {
    override fun observeGroups(): Flow<List<MergeGroup>> = dao.observe().map { rows -> rows.map { it.asExternalModel() } }

    override suspend fun setGroup(kind: MediaKind, fingerprints: List<String>, replacing: Long?): Long? =
        dao.setGroup(kind, fingerprints, replacing)

    override suspend fun dissolve(id: Long) = dao.dissolve(id)
}
