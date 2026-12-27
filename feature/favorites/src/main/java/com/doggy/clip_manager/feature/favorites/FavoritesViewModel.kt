package com.doggy.clip_manager.feature.favorites

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.media.MediaRepository
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.repository.FileInfoRepository
import com.doggy.clip_manager.core.data.repository.FileRepository
import com.doggy.clip_manager.core.data.repository.MediaMetadataRepository
import com.doggy.clip_manager.core.model.FileStamp
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MediaQuery
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

private const val KEY_ONLY = "favorites.only"

@HiltViewModel
internal class FavoritesViewModel @Inject constructor(
    private val infos: FileInfoRepository,
    metadata: MediaMetadataRepository,
    private val media: MediaRepository,
    files: FileRepository,
    archives: ArchiveRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    val root: File = files.rootDir

    private val reloads = MutableStateFlow(0)
    private var following: Job? = null
    private val gridStates = HashMap<FavoriteSection?, LazyGridState>()
    private val archiveFolders = ArchiveFolders(archives)

    private val items: Flow<List<FavoriteItem>> = combine(
        combine(infos.observeByPath(), infos.observeFavoritesInArchives().distinctUntilChanged(), ::Pair),
        metadata.observeAllFavorites(),
        infos.observeFavoriteFolders(),
        files.removableVolumes,
        reloads,
    ) { (byPath, inArchives), favorites, folders, volumes, _ ->
        FavoritesOnDisk(root, volumes, archiveFolders).find(byPath, inArchives, favorites.associate { it.fingerprint to it.kind }, folders)
    }.flowOn(Dispatchers.IO)

    val shelf: StateFlow<FavoritesShelf?> = combine(items, savedState.getStateFlow<FavoriteSection?>(KEY_ONLY, null), ::FavoritesShelf)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _removed = MutableStateFlow<Set<FavoriteItem>>(emptySet())
    val removed: StateFlow<Set<FavoriteItem>> = _removed.asStateFlow()

    fun showOnly(section: FavoriteSection?) {
        savedState[KEY_ONLY] = section
    }

    fun gridStateOf(section: FavoriteSection?): LazyGridState = gridStates.getOrPut(section) { LazyGridState() }

    fun reload() {
        reloads.update { it + 1 }
        following?.cancel()
        following = viewModelScope.launch(Dispatchers.Default) {
            infos.reconcile(
                media.query(MediaQuery(MediaKind.entries.toSet())).mapNotNull { entry ->
                    entry.filePath?.let { FileStamp(it, entry.sizeBytes, entry.dateModifiedSeconds * 1_000) }
                },
            )
        }
    }

    fun unfavorite(item: FavoriteItem) {
        viewModelScope.launch {
            setFavorite(item, favorite = false)
            _removed.update { it + item }
        }
    }

    fun undo() {
        val items = _removed.getAndUpdate { emptySet() }
        viewModelScope.launch { items.forEach { setFavorite(it, favorite = true) } }
    }

    fun forgetRemoved() {
        _removed.value = emptySet()
    }

    private suspend fun setFavorite(item: FavoriteItem, favorite: Boolean) = when (item) {
        is FavoriteItem.Media -> infos.setFavorite(listOf(item.fingerprint), item.kind, favorite)
        is FavoriteItem.Folder -> infos.setFavoriteFolder(item.file.path, favorite)
    }
}
