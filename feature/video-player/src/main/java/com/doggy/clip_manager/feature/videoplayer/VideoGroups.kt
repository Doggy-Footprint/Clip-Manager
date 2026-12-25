package com.doggy.clip_manager.feature.videoplayer

import com.doggy.clip_manager.core.data.repository.FileInfoRepository
import com.doggy.clip_manager.core.data.repository.MergeGroupRepository
import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MergeGroup
import com.doggy.clip_manager.core.model.presentIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject

internal data class GroupedFile(val fingerprint: String, val paths: List<String>) {
    fun pathNear(folder: String?): String = paths.firstOrNull { File(it).parent == folder } ?: paths.first()
}

internal data class VideoGroup(val id: Long, val files: List<GroupedFile>)

internal data class VideoGroups(val all: List<VideoGroup> = emptyList()) {
    private val byPath = all.flatMap { group -> group.files.flatMap { file -> file.paths.map { it to group } } }.toMap()

    fun containing(path: String): VideoGroup? = byPath[path]

    fun withContent(fingerprint: String?): VideoGroup? = all.firstOrNull { group -> group.files.any { it.fingerprint == fingerprint } }
}

internal class MergedVideos @Inject constructor(private val groups: MergeGroupRepository, private val files: FileInfoRepository) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(): Flow<VideoGroups> = groups.observeGroups()
        .map { all -> all.filter { it.kind == MediaKind.VIDEO } }
        .flatMapLatest { merged ->
            if (merged.isEmpty()) flowOf(VideoGroups()) else files.observeByPath().map { merged.onDisk(it) }
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)
}

private fun List<MergeGroup>.onDisk(byPath: Map<String, FileInfo>): VideoGroups {
    val paths = byPath.entries
        .filter { (path, info) -> info.groupId != null && File(path).isFile }
        .groupBy({ it.value.fingerprint }, { it.key })
    return VideoGroups(
        presentIn(paths.keys).map { group -> VideoGroup(group.id, group.fingerprints.map { GroupedFile(it, paths.getValue(it).sorted()) }) },
    )
}
