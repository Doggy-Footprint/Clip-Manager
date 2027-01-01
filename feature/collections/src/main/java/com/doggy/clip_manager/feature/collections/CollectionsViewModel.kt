package com.doggy.clip_manager.feature.collections

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.repository.FileRepository
import com.doggy.clip_manager.core.data.repository.StoredFileRepository
import com.doggy.clip_manager.core.model.StorageVolume
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import javax.inject.Inject

private const val KEY_COLLECTION = "collections.shown"

@HiltViewModel
internal class CollectionsViewModel @Inject constructor(
    private val stored: StoredFileRepository,
    files: FileRepository,
    private val archives: ArchiveRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    val root: File = files.rootDir
    val volumes: StateFlow<List<StorageVolume>> = files.removableVolumes
    val covers = ComicCovers(archives)

    private val collection = savedState.getStateFlow(KEY_COLLECTION, FileCollection.RECENT)
    private val contents = MutableStateFlow<Map<FileCollection, Contents>>(emptyMap())
    private val gridStates = HashMap<FileCollection, LazyGridState>()
    private var loading: Job? = null

    val shelf: StateFlow<Shelf> = combine(collection, contents) { shown, all -> Shelf(shown, all[shown] ?: Contents.Loading) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Shelf(collection.value, Contents.Loading))

    fun gridStateOf(collection: FileCollection): LazyGridState = gridStates.getOrPut(collection) { LazyGridState() }

    fun show(collection: FileCollection) {
        savedState[KEY_COLLECTION] = collection
        reload()
    }

    fun reload() {
        val shown = collection.value
        contents.update { if (it[shown] == Contents.Failed) it - shown else it }
        loading?.cancel()
        loading = viewModelScope.launch {
            val read = withContext(Dispatchers.IO) { read(shown) }
            contents.update { it + (shown to read) }
        }
    }

    private suspend fun read(collection: FileCollection): Contents =
        CollectedFiles(stored, archives, root, volumes.value).find(collection).fold(
            onSuccess = { files -> Contents.Found(files.grouped(byAge = collection == FileCollection.RECENT)) },
            onFailure = { Contents.Failed },
        )

    private fun List<CollectedFile>.grouped(byAge: Boolean): List<FileGroup> {
        val ages = FileAges(Calendar.getInstance())
        return groupBy { if (byAge) ages.of(it.modifiedMillis) else null }.map { (age, files) -> FileGroup(age, files) }
    }
}
