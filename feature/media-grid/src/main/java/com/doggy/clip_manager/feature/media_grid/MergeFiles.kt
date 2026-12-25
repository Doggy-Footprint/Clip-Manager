package com.doggy.clip_manager.feature.media_grid

import android.webkit.MimeTypeMap
import com.doggy.clip_manager.core.data.repository.FileInfoRepository
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.data.repository.MergeGroupRepository
import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MergeGroup
import com.doggy.clip_manager.core.model.SMALLEST_MERGE_GROUP
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.model.presentIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

internal sealed interface MergeResult {
    data class Merged(val files: Int) : MergeResult

    data object Unreadable : MergeResult

    data object SameContent : MergeResult
}

internal class MergeFiles @Inject constructor(
    private val fileInfo: FileInfoRepository,
    private val identities: MediaIdentityRepository,
    private val groups: MergeGroupRepository,
) {
    suspend fun canMerge(sources: List<FileOperationSource>): Boolean {
        if (sources.size < SMALLEST_MERGE_GROUP || sources.commonKind() == null) return false
        val alreadyMerged = groupsOf(sources).singleOrNull() ?: return true
        val infoByPath = fileInfo.observeByPath().first()
        return sources.map { infoByPath[it.path()]?.fingerprint } != alreadyMerged.fingerprints
    }

    suspend fun canDissolve(sources: List<FileOperationSource>): Boolean = groupsOf(sources).isNotEmpty()

    suspend fun merge(sources: List<FileOperationSource>): MergeResult {
        val kind = sources.commonKind() ?: return MergeResult.Unreadable
        val fingerprints = sources.map { source -> source.path()?.let { identities.resolve(it) } ?: return MergeResult.Unreadable }
        if (fingerprints.distinct().size < fingerprints.size) return MergeResult.SameContent
        groups.setGroup(kind, fingerprints)
        return MergeResult.Merged(fingerprints.size)
    }

    suspend fun dissolve(sources: List<FileOperationSource>) = groupsOf(sources).forEach { groups.dissolve(it.id) }

    private suspend fun groupsOf(sources: List<FileOperationSource>): List<MergeGroup> {
        val all = groups.observeGroups().first()
        if (all.isEmpty()) return emptyList()
        val infoByPath = fileInfo.observeByPath().first()
        val chosen = sources.mapNotNullTo(HashSet()) { infoByPath[it.path()]?.groupId }
        return all.filter { it.id in chosen }.presentIn(infoByPath.fingerprintsOnDisk(chosen))
    }

    private suspend fun Map<String, FileInfo>.fingerprintsOnDisk(groupIds: Set<Long>): Set<String> = withContext(Dispatchers.IO) {
        entries.filter { (path, info) -> info.groupId in groupIds && File(path).isFile }.mapTo(HashSet()) { it.value.fingerprint }
    }
}

private fun FileOperationSource.path(): String? = (this as? FileOperationSource.Local)?.file?.path

private fun List<FileOperationSource>.commonKind(): MediaKind? =
    map { source -> source.takeIf { it is FileOperationSource.Local }?.let { mediaKindOf(it.name) } }.distinct().singleOrNull()

private fun mediaKindOf(name: String): MediaKind? = when (ViewerKind.of(name)) {
    ViewerKind.VIDEO -> MediaKind.VIDEO
    ViewerKind.AUDIO -> MediaKind.AUDIO
    ViewerKind.IMAGE -> MediaKind.IMAGE
    ViewerKind.UNSUPPORTED -> mimeKindOf(name.substringAfterLast('.', "").lowercase())
    ViewerKind.PDF, ViewerKind.TEXT, ViewerKind.CBZ -> null
}

private fun mimeKindOf(extension: String): MediaKind? =
    when (MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)?.substringBefore('/')) {
        "video" -> MediaKind.VIDEO
        "audio" -> MediaKind.AUDIO
        "image" -> MediaKind.IMAGE
        else -> null
    }
