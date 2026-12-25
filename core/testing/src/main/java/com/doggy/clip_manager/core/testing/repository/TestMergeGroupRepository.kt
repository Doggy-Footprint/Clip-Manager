package com.doggy.clip_manager.core.testing.repository

import com.doggy.clip_manager.core.data.repository.MergeGroupRepository
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MergeGroup
import com.doggy.clip_manager.core.model.SMALLEST_MERGE_GROUP
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class TestMergeGroupRepository(private val store: TestMetadataStore = TestMetadataStore()) : MergeGroupRepository {
    override fun observeGroups(): Flow<List<MergeGroup>> = store.state.map { it.groups }

    override suspend fun setGroup(kind: MediaKind, fingerprints: List<String>, replacing: Long?): Long? {
        val group = MergeGroup(store.newId(), kind, fingerprints.distinct())
        store.change {
            val others = groups.filterNot { it.id == replacing }.map { it.copy(fingerprints = it.fingerprints - group.fingerprints.toSet()) }
            copy(groups = (others + group).filter { it.fingerprints.size >= SMALLEST_MERGE_GROUP })
        }
        return group.id.takeIf { group.fingerprints.size >= SMALLEST_MERGE_GROUP }
    }

    override suspend fun dissolve(id: Long) = store.change { copy(groups = groups.filterNot { it.id == id }) }
}
