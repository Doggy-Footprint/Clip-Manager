package com.doggy.clip_manager.feature.browser

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.FileListing
import com.doggy.clip_manager.core.data.ListingOptions
import com.doggy.clip_manager.core.data.operation.ArchiveFailure
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.repository.FileInfoRepository
import com.doggy.clip_manager.core.data.repository.FileRepository
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.FileOperationSource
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
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

fun interface LocalFiles {
    suspend fun of(source: FileOperationSource): File
}

private data class SearchRequest(val query: String, val filters: SearchFilters = SearchFilters())

private sealed interface Opened {
    data class Inside(val location: ArchiveLocation) : Opened

    data class NeedsPassword(val wrong: Boolean) : Opened

    data class Failed(val message: String) : Opened
}

@HiltViewModel
class BrowserViewModel @Inject constructor(
    private val fileRepository: FileRepository,
    private val archiveRepository: ArchiveRepository,
    private val optionsStore: ListingOptionsStore,
    fileInfos: FileInfoRepository,
    identities: MediaIdentityRepository,
    private val localFiles: LocalFiles,
    private val savedState: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private val restoredDir = savedState.get<String>(KEY_DIR)?.let(::File)?.takeIf { reachable(it) }
    private val currentDir = MutableStateFlow(restoredDir ?: fileRepository.rootDir)
    private val archiveState = MutableStateFlow<ArchiveLocation?>(null)
    private val reloadCount = MutableStateFlow(0)
    private val options = MutableStateFlow(optionsStore.load())
    private val layout = MutableStateFlow(optionsStore.loadLayout())
    private val searchRequest = MutableStateFlow(restoredDir?.let { savedState.searchRequest() })
    internal val scrollMemory = ScrollMemory()
    internal val nameRequests = mutableStateOf<NameRequest?>(null)
    internal val favorites = EntryFavorites(viewModelScope, fileInfos, identities)

    private val _passwordRequest = MutableStateFlow<FileOperationSource?>(null)
    val passwordRequest: StateFlow<FileOperationSource?> = _passwordRequest.asStateFlow()

    private val _passwordError = MutableStateFlow(false)
    val passwordError: StateFlow<Boolean> = _passwordError.asStateFlow()

    private val _archiveError = MutableStateFlow<String?>(null)
    val archiveError: StateFlow<String?> = _archiveError.asStateFlow()

    private val _lostVolume = MutableStateFlow<StorageVolume?>(null)
    val lostVolume: StateFlow<StorageVolume?> = _lostVolume.asStateFlow()

    private val _missingFolder = MutableStateFlow<File?>(null)
    val missingFolder: StateFlow<File?> = _missingFolder.asStateFlow()

    private val _openingArchive = MutableStateFlow<OpeningArchive?>(null)
    val openingArchive: StateFlow<OpeningArchive?> = _openingArchive.asStateFlow()
    private var archiveOpening: Job? = null

    init {
        val savedArchive = savedState.archiveSource()
        if (restoredDir != null && savedArchive != null) openSource(savedArchive, null, savedState.get<String>(KEY_ARCHIVE_PATH).orEmpty())
        viewModelScope.launch {
            combine(currentDir, archiveState, _openingArchive, searchRequest) { dir, archive, opening, request ->
                savedState[KEY_DIR] = dir.path
                savedState.keepArchiveSource(archive?.source ?: opening?.source)
                savedState[KEY_ARCHIVE_PATH] = archive?.path ?: opening?.path
                savedState.keepSearchRequest(request)
            }.collect()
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
            .transformLatest { (dir, archive, volumes) ->
                val entries = if (archive != null) {
                    archiveRepository.list(archive.archive, archive.path, archive.password).entries.map {
                        FileEntry(File(archive.archive, it.path), it.isDirectory, isVideo = false, sizeBytes = it.size)
                    }
                } else {
                    fileRepository.list(dir)
                }
                emit(BrowserUiState.Success(currentDir = dir, root = fileRepository.rootDir, entries = entries, archive = archive, volumes = volumes))
                if (archive == null) favorites.follow(entries)
            }

    val uiState: StateFlow<BrowserUiState> = combine(listing, options, layout) { success, options, layout ->
        success.copy(entries = FileListing.arrange(success.entries, options), options = options, layout = layout)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BrowserUiState.Loading)

    @OptIn(ExperimentalCoroutinesApi::class)
    val search: StateFlow<FolderSearch?> = combine(searchRequest, currentDir, options) { request, dir, options ->
        request?.let { Triple(it, dir, options) }
    }.flatMapLatest { search ->
        search?.let { (request, dir, options) -> searchKeepingResults(dir, request, options) } ?: flowOf(null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun searchKeepingResults(dir: File, request: SearchRequest, options: ListingOptions): Flow<FolderSearch> = channelFlow {
        var shown: FolderSearch? = null
        reloadCount.collectLatest {
            val walk = shown?.let { refreshSearch(it, dir, options, fileRepository::list) } ?: searchFolder(dir, request.query, options, request.filters, fileRepository::list)
            walk.collect {
                shown = it
                send(it)
            }
        }
    }

    val favoriteFolders: StateFlow<List<FavoriteFolder>> = combine(favorites.folders, fileRepository.removableVolumes, reloadCount) { dirs, volumes, _ ->
        dirs.map { FavoriteFolder(it, missing = !reachable(it, volumes)) }
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val spaces: StateFlow<Map<File, StorageSpace>> = combine(fileRepository.removableVolumes, reloadCount) { volumes, _ ->
        (listOf(fileRepository.rootDir) + volumes.map { it.root }).mapNotNull { root -> spaceOf(root)?.let { root to it } }.toMap()
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private fun reachable(dir: File, volumes: List<StorageVolume> = fileRepository.removableVolumes.value): Boolean =
        (dir.startsWith(fileRepository.rootDir) || volumes.holding(dir) != null) && dir.isDirectory

    fun setSearch(query: String?) {
        searchRequest.update { open -> query?.let { open?.copy(query = it) ?: SearchRequest(it) } }
    }

    fun setSearchFilters(filters: SearchFilters) {
        searchRequest.update { it?.copy(filters = filters) }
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

    fun openArchive(file: File, password: CharArray? = null, path: String = "") =
        openSource(FileOperationSource.Local(file), password, path)

    fun openReceived(source: FileOperationSource) {
        if (source !is FileOperationSource.Local) return openSource(source, null, "")
        cancelArchiveOpening()
        archiveOpening = viewModelScope.launch {
            val dir = source.file
            val (isArchive, found) = withContext(Dispatchers.IO) { (isArchiveName(dir.name) && !dir.isDirectory) to reachable(dir) }
            archiveOpening = null
            if (isArchive) openSource(source, null, "") else enter(dir, found)
        }
    }

    private fun openSource(source: FileOperationSource, password: CharArray?, path: String) {
        archiveOpening?.cancel()
        _openingArchive.value = OpeningArchive(source, path)
        archiveOpening = viewModelScope.launch {
            val opened = open(source, password, path)
            archiveOpening = null
            _openingArchive.value = null
            when (opened) {
                is Opened.NeedsPassword -> {
                    _passwordError.value = opened.wrong
                    _passwordRequest.value = source
                }
                is Opened.Inside -> {
                    _passwordError.value = false
                    _passwordRequest.value = null
                    val location = opened.location
                    val dir = if (location.received) currentDir.value else location.archive.parentFile ?: currentDir.value
                    moveTo(dir, location)
                }
                is Opened.Failed -> _archiveError.value = opened.message
            }
        }
    }

    private suspend fun open(source: FileOperationSource, password: CharArray?, path: String): Opened {
        val file = try {
            withContext(Dispatchers.IO) { localFiles.of(source) }
        } catch (_: IOException) {
            return Opened.Failed(SOURCE_UNREADABLE)
        } catch (_: SecurityException) {
            return Opened.Failed(SOURCE_UNREADABLE)
        }
        val listing = archiveRepository.list(file, path, password)
        return when (val reason = listing.failureReason) {
            ArchiveFailure.WRONG_PASSWORD -> Opened.NeedsPassword(wrong = true)
            ArchiveFailure.PASSWORD_REQUIRED -> Opened.NeedsPassword(wrong = false)
            null -> {
                val readOnly = listing.readOnly || source !is FileOperationSource.Local
                val picturesOnly = archiveRepository.holdsOnlyPictures(file, password)
                Opened.Inside(ArchiveLocation(file, path, password, readOnly, source, picturesOnly))
            }
            else -> Opened.Failed(reason.message)
        }
    }

    fun cancelArchiveOpening() {
        archiveOpening?.cancel()
        archiveOpening = null
        _openingArchive.value = null
    }

    fun submitArchivePassword(password: CharArray) {
        val source = _passwordRequest.value ?: return
        openSource(source, password, "")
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
        searchRequest.value = null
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
            is Place.Folder -> enter(place.dir, reachable(place.dir))
            is Place.InArchive -> archiveState.value?.let { moveTo(currentDir.value, it.copy(path = place.path)) }
        }
    }

    private fun enter(dir: File, found: Boolean) {
        if (found) return moveTo(dir, null)
        _missingFolder.value = dir
        reload()
    }

    private fun moveTo(dir: File, archive: ArchiveLocation?) {
        cancelArchiveOpening()
        searchRequest.value = null
        scrollMemory.enter(from = archiveState.value?.location ?: currentDir.value, to = archive?.location ?: dir)
        currentDir.value = dir
        archiveState.value = archive
    }

    fun reload() {
        options.value = optionsStore.load()
        layout.value = optionsStore.loadLayout()
        reloadCount.value++
    }

    private fun internalPath(entryFile: File, archive: File): String =
        entryFile.path.removePrefix(archive.path).trim('/')
}

private const val KEY_DIR = "browser.dir"
private const val KEY_ARCHIVE = "browser.archive"
private const val KEY_RECEIVED_URI = "browser.receivedUri"
private const val KEY_RECEIVED_NAME = "browser.receivedName"
private const val KEY_ARCHIVE_PATH = "browser.archivePath"
private const val KEY_QUERY = "browser.query"
private const val KEY_TYPES = "browser.filterTypes"
private const val KEY_MODIFIED = "browser.filterModified"
private const val KEY_MIN_SIZE = "browser.filterMinSize"
private const val SOURCE_UNREADABLE = "보낸 앱에서 파일을 읽지 못했습니다"

private fun SavedStateHandle.archiveSource(): FileOperationSource? {
    get<String>(KEY_ARCHIVE)?.let { return FileOperationSource.Local(File(it)) }
    val uri = get<String>(KEY_RECEIVED_URI) ?: return null
    return FileOperationSource.Content(uri, get<String>(KEY_RECEIVED_NAME).orEmpty())
}

private fun SavedStateHandle.keepArchiveSource(source: FileOperationSource?) {
    set(KEY_ARCHIVE, (source as? FileOperationSource.Local)?.file?.path)
    set(KEY_RECEIVED_URI, (source as? FileOperationSource.Content)?.uri)
    set(KEY_RECEIVED_NAME, (source as? FileOperationSource.Content)?.name)
}

private fun SavedStateHandle.searchRequest(): SearchRequest? {
    val query = get<String>(KEY_QUERY) ?: return null
    val types = get<ArrayList<String>>(KEY_TYPES).orEmpty()
    val filters = SearchFilters(
        types = EntryType.entries.filterTo(HashSet()) { it.name in types },
        modified = ModifiedWithin.entries.firstOrNull { it.name == get<String>(KEY_MODIFIED) },
        minSize = MinSize.entries.firstOrNull { it.name == get<String>(KEY_MIN_SIZE) },
    )
    return SearchRequest(query, filters)
}

private fun SavedStateHandle.keepSearchRequest(request: SearchRequest?) {
    set(KEY_QUERY, request?.query)
    set(KEY_TYPES, request?.filters?.types?.mapTo(ArrayList()) { it.name })
    set(KEY_MODIFIED, request?.filters?.modified?.name)
    set(KEY_MIN_SIZE, request?.filters?.minSize?.name)
}
