package com.doggy.clip_manager.feature.fileinfo

import com.doggy.clip_manager.core.data.repository.FileRepository
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.ViewerKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File

internal typealias PathsByKind = Map<MediaKind, Collection<String>>

internal data class SelectionTargets(val folders: List<File>, val files: PathsByKind, val withoutPath: Int, val otherTypes: Int)

internal data class ReadProgress(val done: Int, val total: Int)

internal fun mediaKindOf(name: String): MediaKind? = when (ViewerKind.of(name)) {
    ViewerKind.VIDEO -> MediaKind.VIDEO
    ViewerKind.AUDIO -> MediaKind.AUDIO
    ViewerKind.IMAGE -> MediaKind.IMAGE
    ViewerKind.PDF, ViewerKind.TEXT, ViewerKind.CBZ, ViewerKind.UNSUPPORTED -> null
}

internal fun targetsOf(sources: List<FileOperationSource>): SelectionTargets {
    val local = sources.filterIsInstance<FileOperationSource.Local>().map { it.file }
    val (folders, files) = local.partition { it.isDirectory }
    val media = files.pathsByKind()
    return SelectionTargets(folders, media, withoutPath = sources.size - local.size, otherTypes = files.size - media.values.sumOf { it.size })
}

internal fun FileRepository.mediaUnder(folders: List<File>): Flow<PathsByKind> = flow {
    val pending = ArrayDeque(folders)
    while (pending.isNotEmpty()) {
        val (children, files) = list(pending.removeFirst()).filterNot { it.file.name.startsWith(".") }.partition { it.isDirectory }
        pending += children.map { it.file }
        emit(files.map { it.file }.pathsByKind())
    }
}.flowOn(Dispatchers.IO)

private fun List<File>.pathsByKind(): Map<MediaKind, List<String>> = buildMap<MediaKind, MutableList<String>> {
    for (file in this@pathsByKind) mediaKindOf(file.name)?.let { getOrPut(it) { mutableListOf() }.add(file.path) }
}

internal suspend fun MediaIdentityRepository.fingerprintsOf(paths: Collection<String>, onRead: (ReadProgress) -> Unit): Map<String, String> {
    val found = LinkedHashMap<String, String>()
    paths.forEachIndexed { index, path ->
        onRead(ReadProgress(index, paths.size))
        resolve(path)?.let { found[path] = it }
    }
    return found
}
