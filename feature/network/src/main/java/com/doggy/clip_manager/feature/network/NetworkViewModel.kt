package com.doggy.clip_manager.feature.network

import android.content.Context
import android.os.Environment
import androidx.annotation.StringRes
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.NaturalOrder
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.repository.FileRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.feature.network.provider.RemoteAddress
import com.doggy.clip_manager.feature.network.provider.remoteAuthorityOf
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

private const val KEY_SERVER = "network.server"
private const val KEY_PATH = "network.path"

private val foldersFirst = compareBy<RemoteEntry> { !it.isFolder }.thenBy(NaturalOrder) { it.name }

internal data class Place(val serverId: String, val path: RemotePath)

internal sealed interface FolderState {
    data object Loading : FolderState

    data object NotConnected : FolderState

    data class Shown(val entries: List<RemoteEntry>, val truncated: Boolean = false) : FolderState

    data class Failed(val failure: RemoteFailure) : FolderState
}

@HiltViewModel
internal class NetworkViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val store: ServerStore,
    private val clients: RemoteClients,
    private val files: FileRepository,
    private val archives: ArchiveRepository,
    private val freeSpace: FreeSpace,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val authority = remoteAuthorityOf(context.packageName)
    private val cacheDir = context.cacheDir

    val saved: StateFlow<SavedServers> = store.saved

    private val _place = MutableStateFlow(rememberedPlace())
    val place: StateFlow<Place?> = _place.asStateFlow()

    private val _folder = MutableStateFlow<FolderState>(FolderState.NotConnected)
    val folder: StateFlow<FolderState> = _folder.asStateFlow()

    private val _draft = MutableStateFlow<ServerDraft?>(null)
    val draft: StateFlow<ServerDraft?> = _draft.asStateFlow()

    private val _message = MutableStateFlow<Int?>(null)
    val message: StateFlow<Int?> = _message.asStateFlow()

    private val visited = HashMap<RemotePath, FolderState.Shown>()
    private val gridStates = HashMap<Place, LazyGridState>()
    private var loading: Job? = null

    init {
        reloadServers()
        _place.value?.takeIf { clients.alreadyTapped(it.serverId) != null }?.let(::load)
    }

    fun reloadServers() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.load() }
            if (_draft.value == null) _draft.value = savedState.rememberedDraft((saved.value as? SavedServers.Readable)?.servers.orEmpty())
        }
    }

    fun gridStateOf(place: Place): LazyGridState = gridStates.getOrPut(place) { LazyGridState() }

    fun sourceOf(at: Place, entry: RemoteEntry): FileOperationSource.Content? =
        at.path.child(entry.name)?.let { RemoteAddress(at.serverId, it).toSource(authority) }

    fun isArchive(entry: RemoteEntry): Boolean = archives.isArchive(File(entry.name))

    fun connect(serverId: String) {
        visited.clear()
        gridStates.clear()
        goTo(Place(serverId, RemotePath.ROOT))
    }

    fun enter(folder: RemoteEntry) {
        val at = _place.value ?: return
        at.path.child(folder.name)?.let { goTo(at.copy(path = it)) }
    }

    fun up() {
        val at = _place.value ?: return
        visited.keys.removeAll { it.segments.size >= at.path.segments.size }
        val parent = at.path.parent
        if (parent == null || _folder.value == FolderState.NotConnected) leave() else goTo(at.copy(path = parent))
    }

    fun refresh() {
        val at = _place.value ?: return
        visited.remove(at.path)
        load(at)
    }

    private fun goTo(at: Place) {
        remember(at)
        val known = visited[at.path]
        if (known == null) return load(at)
        loading?.cancel()
        _folder.value = known
    }

    private fun leave() {
        loading?.cancel()
        remember(null)
        _folder.value = FolderState.NotConnected
    }

    private fun load(at: Place) {
        loading?.cancel()
        _folder.value = FolderState.Loading
        loading = viewModelScope.launch {
            _folder.value = try {
                runInterruptible(Dispatchers.IO) { clients.tapped(at.serverId).list(at.path).inOrder() }.also { visited[at.path] = it }
            } catch (e: RemoteException) {
                ensureActive()
                FolderState.Failed(e.failure)
            }
        }
    }

    fun startAdding() = edit(ServerDraft())

    fun startEditing(server: RemoteServer) = edit(ServerDraft(server))

    fun changeDraft(draft: ServerDraft) = edit(draft.copy(problem = null))

    fun dropDraft() = edit(null)

    private fun edit(draft: ServerDraft?) {
        _draft.value = draft
        savedState.rememberDraft(draft)
    }

    fun saveDraft() {
        val draft = _draft.value ?: return
        val problem = draft.check()
        val server = draft.toServer()
        if (problem != null || server == null) return _draft.update { it?.copy(problem = problem ?: DraftProblem.HOST) }
        edit(null)
        viewModelScope.launch {
            val password = draft.password.takeIf { it.isNotEmpty() }?.toCharArray()
            if (!changingServers(R.string.feature_network_save_failed) { store.save(server, password) }) return@launch edit(draft)
            val outdated = forgetClient(server.id)
            connect(server.id)
            hangUp(outdated)
        }
    }

    fun remove(server: RemoteServer) {
        if (_place.value?.serverId == server.id) leave()
        viewModelScope.launch {
            if (changingServers(R.string.feature_network_remove_failed) { store.remove(server.id) }) hangUp(forgetClient(server.id))
        }
    }

    private suspend fun forgetClient(serverId: String): RemoteClient? = withContext(Dispatchers.IO) { clients.forget(serverId) }

    private suspend fun hangUp(client: RemoteClient?) = withContext(Dispatchers.IO) { client?.close() }

    fun startOver() {
        leave()
        viewModelScope.launch { changingServers(R.string.feature_network_save_failed) { store.startOver() } }
    }

    private suspend fun changingServers(@StringRes failed: Int, change: () -> Unit): Boolean = try {
        withContext(Dispatchers.IO) { change() }
        true
    } catch (e: IOException) {
        _message.value = failed
        false
    }

    fun consumeMessage() {
        _message.value = null
    }

    suspend fun roomToDownload(bytes: Long): Room = withContext(Dispatchers.IO) { freeSpace.roomIn(files.rootDir, bytes) }

    suspend fun roomToOpen(bytes: Long): Room = withContext(Dispatchers.IO) { freeSpace.roomIn(cacheDir, bytes) }

    fun download(operations: OperationViewModel, sources: List<FileOperationSource>, room: Room.Enough) {
        viewModelScope.launch {
            val folder = withContext(Dispatchers.IO) { File(files.rootDir, Environment.DIRECTORY_DOWNLOADS).apply { mkdirs() } }
            when (operations.download(sources, folder, room.bytes)) {
                DownloadEnd.REFUSED_WHILE_BUSY -> _message.value = R.string.feature_network_busy
                DownloadEnd.STOPPED_WITHOUT_ROOM -> _message.value = R.string.feature_network_stopped_without_room
                DownloadEnd.FINISHED -> Unit
            }
        }
    }

    private fun remember(at: Place?) {
        _place.value = at
        savedState[KEY_SERVER] = at?.serverId
        savedState[KEY_PATH] = at?.let { ArrayList(it.path.segments) }
    }

    private fun rememberedPlace(): Place? {
        val serverId = savedState.get<String>(KEY_SERVER) ?: return null
        val path = RemotePath.of(savedState.get<ArrayList<String>>(KEY_PATH).orEmpty()) ?: return null
        return Place(serverId, path)
    }
}

private fun RemoteListing.inOrder() = FolderState.Shown(entries.filterNot { it.hidden }.distinctBy { it.name }.sortedWith(foldersFirst), truncated)
