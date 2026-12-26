package com.doggy.clip_manager.core.data.repository

import com.doggy.clip_manager.core.database.dao.FileIdentityDao
import com.doggy.clip_manager.core.database.dao.RecentPlaybackDao
import com.doggy.clip_manager.core.database.model.RecentPlaybackEntity
import com.doggy.clip_manager.core.database.model.asExternalModel
import com.doggy.clip_manager.core.model.RecentPlayback
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

internal class OfflineRecentPlaybackRepository @Inject constructor(
    private val dao: RecentPlaybackDao,
    private val identities: FileIdentityDao,
) : RecentPlaybackRepository {
    override fun observeRecent(limit: Int): Flow<List<RecentPlayback>> =
        dao.observeRecent(limit).map { entities -> entities.map { it.asExternalModel() } }

    override suspend fun latest(path: String, fingerprint: String?): RecentPlayback? = dao.latest(path, fingerprint)?.asExternalModel()

    override suspend fun record(playback: RecentPlayback) {
        val fingerprint = playback.fingerprint ?: identities.getByPath(playback.path)?.fingerprint
        dao.upsert(RecentPlaybackEntity(playback.path, playback.lastPositionMs, playback.playedAtMs, fingerprint))
    }
}
