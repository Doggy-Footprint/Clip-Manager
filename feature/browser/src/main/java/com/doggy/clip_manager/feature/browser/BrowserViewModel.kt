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
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

fun interface LocalFiles {
    suspend fun of(source: FileOperationSource): File
}

data class ArchiveLocation(
    val archive: File,
    val path: String,
    val password: CharArray?,
    val readOnly: Boolean,
    val source: FileOperationSource,
    val picturesOnly: Boolean,
) {
    val location: File get() = File(archive, path)
    val received: Boolean get() = source !is FileOperationSource.Local
}

data class OpeningArchive(val source: FileOperationSource, val path: String)

private sealed interface Opened {
    data class Inside(val location: ArchiveLocation) : Opened

    data class NeedsPassword(val wrong: Boolean) : Opened

    data class Failed(val message: String) : Opened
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
    private val localFiles: LocalFiles,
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
            combine(currentDir, archiveState, _openingArchive, searchQuery) { dir, archive, opening, query ->
                savedState[KEY_DIR] = dir.path
                savedState.keepArchiveSource(archive?.source ?: opening?.source)
                savedState[KEY_ARCHIVE_PATH] = archive?.path ?: opening?.path
                savedState[KEY_QUERY] = query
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

    val spaces: StateFlow<Map<File, StorageSpace>> = combine(fileRepository.removableVolumes, reloadCount) { volumes, _ ->
        (listOf(fileRepository.rootDir) + volumes.map { it.root }).mapNotNull { root -> spaceOf(root)?.let { root to it } }.toMap()
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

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
private const val KEY_RECEIVED_URI = "browser.receivedUri"
private const val KEY_RECEIVED_NAME = "browser.receivedName"
private const val KEY_ARCHIVE_PATH = "browser.archivePath"
private const val KEY_QUERY = "browser.query"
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

internal fun BrowserUiState.Success.currentDestination(): OperationDestination =
    archive?.let { OperationDestination.ArchiveDirectory(it.archive, it.path) } ?: OperationDestination.Directory(currentDir)
