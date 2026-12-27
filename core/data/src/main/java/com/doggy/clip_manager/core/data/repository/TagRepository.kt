package com.doggy.clip_manager.core.data.repository

import com.doggy.clip_manager.core.database.dao.TagDao
import com.doggy.clip_manager.core.database.model.TagEntity
import com.doggy.clip_manager.core.database.model.asExternalModel
import com.doggy.clip_manager.core.model.LabelName
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.Tag
import com.doggy.clip_manager.core.model.TagGender
import com.doggy.clip_manager.core.model.TagUse
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

interface TagRepository {
    fun observeTags(kind: MediaKind): Flow<List<TagUse>>

    suspend fun create(kind: MediaKind, name: LabelName, gender: TagGender = TagGender.NONE): Tag

    suspend fun rename(id: Long, name: LabelName)

    suspend fun setStarred(id: Long, starred: Boolean)

    suspend fun delete(id: Long)

    suspend fun attach(fingerprints: Collection<String>, tagIds: Collection<Long>)

    suspend fun detach(fingerprints: Collection<String>, tagIds: Collection<Long>)
}

internal class OfflineTagRepository @Inject constructor(private val dao: TagDao) : TagRepository {
    override fun observeTags(kind: MediaKind): Flow<List<TagUse>> = dao.observe(kind).map { rows -> rows.map { it.asExternalModel() } }

    override suspend fun create(kind: MediaKind, name: LabelName, gender: TagGender): Tag =
        dao.findOrCreate(TagEntity.of(kind, gender, name)).asExternalModel()

    override suspend fun rename(id: Long, name: LabelName) = dao.rename(id, name.text, name.matchKey)

    override suspend fun setStarred(id: Long, starred: Boolean) = dao.setStarred(id, starred)

    override suspend fun delete(id: Long) = dao.delete(id)

    override suspend fun attach(fingerprints: Collection<String>, tagIds: Collection<Long>) = dao.attach(fingerprints, tagIds)

    override suspend fun detach(fingerprints: Collection<String>, tagIds: Collection<Long>) = dao.detach(fingerprints, tagIds)
}
