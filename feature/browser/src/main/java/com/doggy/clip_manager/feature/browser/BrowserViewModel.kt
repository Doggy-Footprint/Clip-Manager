package com.doggy.clip_manager.feature.browser

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.FileListing
import com.doggy.clip_manager.core.data.ListingOptions
import com.doggy.clip_manager.core.data.operation.ArchiveFailure
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.OperationDestination
import com.doggy.clip_manager.core.data.repository.FileRepository
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.model.holding
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class ArchiveLocation(val archive: File, val path: String, val password: CharArray?, val readOnly: Boolean) {
    val location: File get() = File(archive, path)
}

sealed interface BrowserUiState {
    data object Loading : BrowserUiState

    data class Success(
        val currentDir: File,
        val root: File,
        val entries: List<FileEntry>,
        val archive: ArchiveLocation? = null,
        val options: ListingOptions = ListingOptions(),
        val layout: EntryLayout = EntryLayout.LIST,
        val volumes: List<StorageVolume> = emptyList(),
    ) : BrowserUiState {
        val volume: StorageVolume? get() = volumes.holding(currentDir)
        val volumeRoot: File get() = volume?.root ?: root
        fun rootLabel(internalLabel: String): String = volume?.label ?: internalLabel
        val isAtRoot: Boolean get() = archive == null && currentDir.absolutePath == volumeRoot.absolutePath
        val location: File get() = archive?.location ?: currentDir
    }
}

@HiltViewModel
class BrowserViewModel @Inject constructor(
    private val fileRepository: FileRepository,
    private val archiveRepository: ArchiveRepository,
    private val optionsStore: ListingOptionsStore,
    private val bookmarkStore: BookmarkStore,
    private val savedState: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private val restoredDir = savedState.get<String>(KEY_DIR)?.let(::File)?.takeIf { reachable(it) }
    private val currentDir = MutableStateFlow(restoredDir ?: fileRepository.rootDir)
    private val archiveState = MutableStateFlow<ArchiveLocation?>(null)
    private val reloadCount = MutableStateFlow(0)
    private val options = MutableStateFlow(optionsStore.load())
    private val layout = MutableStateFlow(optionsStore.loadLayout())
    private val searchQuery = MutableStateFlow(restoredDir?.let { savedState.get<String>(KEY_QUERY) })
    internal val scrollMemory = ScrollMemory()
    internal val nameRequests = mutableStateOf<NameRequest?>(null)
    private val bookmarkDirs = MutableStateFlow(bookmarkStore.load())

    private val _passwordRequest = MutableStateFlow<File?>(null)
    val passwordRequest: StateFlow<File?> = _passwordRequest.asStateFlow()

    private val _passwordError = MutableStateFlow(false)
    val passwordError: StateFlow<Boolean> = _passwordError.asStateFlow()

    private val _archiveError = MutableStateFlow<String?>(null)
    val archiveError: StateFlow<String?> = _archiveError.asStateFlow()

    private val _lostVolume = MutableStateFlow<StorageVolume?>(null)
    val lostVolume: StateFlow<StorageVolume?> = _lostVolume.asStateFlow()

    private val _missingFolder = MutableStateFlow<File?>(null)
    val missingFolder: StateFlow<File?> = _missingFolder.asStateFlow()

    private val _openingArchive = MutableStateFlow<File?>(null)
    val openingArchive: StateFlow<File?> = _openingArchive.asStateFlow()
    private var archiveOpening: Job? = null

    init {
        val savedArchive = savedState.get<String>(KEY_ARCHIVE)?.let(::File)
        if (restoredDir != null && savedArchive != null) reopenArchive(savedArchive, savedState.get<String>(KEY_ARCHIVE_PATH).orEmpty())
        viewModelScope.launch {
            combine(currentDir, archiveState, searchQuery) { dir, archive, query -> Triple(dir, archive, query) }.collect { (dir, archive, query) ->
                savedState[KEY_DIR] = dir.path
                savedState[KEY_ARCHIVE] = archive?.archive?.path
                savedState[KEY_ARCHIVE_PATH] = archive?.path
                savedState[KEY_QUERY] = query
            }
        }
        viewModelScope.launch {
            var mounted = fileRepository.removableVolumes.value
            fileRepository.removableVolumes.collect { now ->
                val lost = mounted.holding(currentDir.value)?.takeIf { it !in now }
                mounted = now
                if (lost != null) returnHome(lost)
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val listing: Flow<BrowserUiState.Success> =
        combine(currentDir, archiveState, fileRepository.removableVolumes, reloadCount) { dir, archive, volumes, _ -> Triple(dir, archive, volumes) }
            .mapLatest { (dir, archive, volumes) ->
                val entries = if (archive != null) {
                    archiveRepository.list(archive.archive, archive.path, archive.password).entries.map {
                        FileEntry(File(archive.archive, it.path), it.isDirectory, isVideo = false, sizeBytes = it.size)
                    }
                } else {
                    fileRepository.list(dir)
                }
                BrowserUiState.Success(currentDir = dir, root = fileRepository.rootDir, entries = entries, archive = archive, volumes = volumes)
            }

    val uiState: StateFlow<BrowserUiState> = combine(listing, options, layout) { success, options, layout ->
        success.copy(entries = FileListing.arrange(success.entries, options), options = options, layout = layout)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BrowserUiState.Loading)

    @OptIn(ExperimentalCoroutinesApi::class)
    val search: StateFlow<FolderSearch?> = combine(searchQuery, currentDir, options) { query, dir, options ->
        query?.let { Triple(it, dir, options) }
    }.flatMapLatest { request ->
        request?.let { (query, dir, options) -> searchKeepingResults(dir, query, options) } ?: flowOf(null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun searchKeepingResults(dir: File, query: String, options: ListingOptions): Flow<FolderSearch> = channelFlow {
        var shown: FolderSearch? = null
        reloadCount.collectLatest {
            val walk = shown?.let { refreshSearch(it, dir, options, fileRepository::list) } ?: searchFolder(dir, query, options, fileRepository::list)
            walk.collect {
                shown = it
                send(it)
            }
        }
    }

    val bookmarks: StateFlow<List<Bookmark>> = combine(bookmarkDirs, fileRepository.removableVolumes, reloadCount) { dirs, volumes, _ ->
        dirs.map { Bookmark(it, missing = !reachable(it, volumes)) }
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private fun reachable(dir: File, volumes: List<StorageVolume> = fileRepository.removableVolumes.value): Boolean =
        (dir.startsWith(fileRepository.rootDir) || volumes.holding(dir) != null) && dir.isDirectory

    fun toggleBookmark(dir: File) {
        bookmarkStore.save(bookmarkDirs.updateAndGet { dirs -> if (dir in dirs) dirs - dir else dirs + dir })
    }

    fun setSearch(query: String?) {
        searchQuery.value = query
    }

    fun setOptions(next: ListingOptions) {
        options.value = next
        optionsStore.save(next)
    }

    fun setLayout(next: EntryLayout) {
        layout.value = next
        optionsStore.saveLayout(next)
    }

    fun open(entry: FileEntry) {
        if (!entry.isDirectory) return
        val archive = archiveState.value
        if (archive != null) {
            moveTo(currentDir.value, archive.copy(path = internalPath(entry.file, archive.archive)))
        } else {
            moveTo(entry.file, null)
        }
    }

    fun openArchive(file: File, password: CharArray? = null) {
        archiveOpening?.cancel()
        _openingArchive.value = file
        archiveOpening = viewModelScope.launch {
            val listing = archiveRepository.list(file, "", password)
            archiveOpening = null
            _openingArchive.value = null
            val reason = listing.failureReason
            when (reason) {
                ArchiveFailure.WRONG_PASSWORD -> {
                    _passwordError.value = true
                    _passwordRequest.value = file
                }
                ArchiveFailure.PASSWORD_REQUIRED -> {
                    _passwordError.value = false
                    _passwordRequest.value = file
                }
                null -> {
                    _passwordError.value = false
                    _passwordRequest.value = null
                    moveTo(file.parentFile ?: currentDir.value, ArchiveLocation(file, "", password, listing.readOnly))
                }
                else -> _archiveError.value = reason.message
            }
        }
    }

    fun cancelArchiveOpening() {
        archiveOpening?.cancel()
        archiveOpening = null
        _openingArchive.value = null
    }

    private fun reopenArchive(file: File, path: String) {
        viewModelScope.launch {
            val listing = archiveRepository.list(file, path)
            if (listing.failureReason == null && archiveState.value == null && currentDir.value == file.parentFile) {
                archiveState.value = ArchiveLocation(file, path, null, listing.readOnly)
            }
        }
    }

    fun submitArchivePassword(password: CharArray) {
        val file = _passwordRequest.value ?: return
        openArchive(file, password)
    }

    fun cancelArchivePassword() {
        _passwordRequest.value = null
        _passwordError.value = false
    }

    fun dismissArchiveError() {
        _archiveError.value = null
    }

    fun navigateUp(): Boolean {
        val archive = archiveState.value
        if (archive != null) {
            archiveState.value = if (archive.path.isEmpty()) null else archive.copy(path = archive.path.substringBeforeLast('/', ""))
            return true
        }
        val dir = currentDir.value
        val root = fileRepository.removableVolumes.value.holding(dir)?.root ?: fileRepository.rootDir
        if (dir.absolutePath == root.absolutePath) return false
        cancelArchiveOpening()
        searchQuery.value = null
        currentDir.value = dir.parentFile ?: root
        return true
    }

    fun consumeLostVolume() {
        _lostVolume.value = null
    }

    fun consumeMissingFolder() {
        _missingFolder.value = null
    }

    private fun returnHome(lost: StorageVolume) {
        _lostVolume.value = lost
        moveTo(fileRepository.rootDir, null)
    }

    internal fun goTo(place: Place) {
        when (place) {
            is Place.Folder -> if (reachable(place.dir)) {
                moveTo(place.dir, null)
            } else {
                _missingFolder.value = place.dir
                reload()
            }
            is Place.InArchive -> archiveState.value?.let { moveTo(currentDir.value, it.copy(path = place.path)) }
        }
    }

    private fun moveTo(dir: File, archive: ArchiveLocation?) {
        cancelArchiveOpening()
        searchQuery.value = null
        scrollMemory.enter(from = archiveState.value?.location ?: currentDir.value, to = archive?.location ?: dir)
        currentDir.value = dir
        archiveState.value = archive
    }

    fun reload() {
        reloadCount.value++
    }

    private fun internalPath(entryFile: File, archive: File): String =
        entryFile.path.removePrefix(archive.path).trim('/')
}

private const val KEY_DIR = "browser.dir"
private const val KEY_ARCHIVE = "browser.archive"
private const val KEY_ARCHIVE_PATH = "browser.archivePath"
private const val KEY_QUERY = "browser.query"

internal fun BrowserUiState.Success.currentDestination(): OperationDestination =
    archive?.let { OperationDestination.ArchiveDirectory(it.archive, it.path) } ?: OperationDestination.Directory(currentDir)
