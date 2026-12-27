package com.doggy.clip_manager.feature.browser

import com.doggy.clip_manager.core.data.repository.FileInfoRepository
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.FileStamp
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.ViewerKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

internal fun mediaKindOf(name: String): MediaKind? = when (ViewerKind.of(name)) {
    ViewerKind.VIDEO -> MediaKind.VIDEO
    ViewerKind.AUDIO -> MediaKind.AUDIO
    ViewerKind.IMAGE -> MediaKind.IMAGE
    ViewerKind.PDF, ViewerKind.TEXT, ViewerKind.CBZ, ViewerKind.UNSUPPORTED -> null
}

internal class EntryFavorites(
    private val scope: CoroutineScope,
    private val infos: FileInfoRepository,
    private val identities: MediaIdentityRepository,
) {
    val folders: Flow<List<File>> = infos.observeFavoriteFolders().map { paths -> paths.map(::File) }

    val paths: StateFlow<Set<String>> = combine(infos.observeByPath(), infos.observeFavoriteFolders()) { files, folders ->
        files.filterValues { it.favorite }.keys + folders
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptySet())

    private val _unreadable = MutableStateFlow<File?>(null)
    val unreadable: StateFlow<File?> = _unreadable.asStateFlow()

    fun set(file: File, kind: MediaKind?, favorite: Boolean) {
        scope.launch {
            if (kind == null) return@launch infos.setFavoriteFolder(file.path, favorite)
            val fingerprint = identities.resolve(file.path)
            if (fingerprint == null) _unreadable.value = file else infos.setFavorite(listOf(fingerprint), kind, favorite)
        }
    }

    fun consumeUnreadable() {
        _unreadable.value = null
    }

    suspend fun follow(entries: List<FileEntry>) =
        infos.reconcile(entries.filterNot { it.isDirectory }.map { FileStamp(it.file.path, it.sizeBytes, it.modifiedMillis ?: 0L) })
}
