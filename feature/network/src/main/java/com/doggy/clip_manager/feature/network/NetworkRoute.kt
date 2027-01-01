package com.doggy.clip_manager.feature.network

import android.content.Context
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.data.operation.ConflictPolicy
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.handoff.rememberFileHandoff
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.operation.ConflictDialog
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.operation.PropertiesHost
import com.doggy.clip_manager.core.ui.rememberStoragePermissionState
import kotlinx.coroutines.launch

private const val LARGE_COPY_BYTES = 100L * 1024 * 1024

private val readWithoutACopy = setOf(ViewerKind.AUDIO, ViewerKind.IMAGE)

@Composable
internal fun NetworkRoute(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    navigator: ExtensionNavigator = LocalExtensionNavigator.current,
    viewModel: NetworkViewModel = hiltViewModel(),
    operations: OperationViewModel = hiltViewModel(),
) {
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val place by viewModel.place.collectAsStateWithLifecycle()
    val folder by viewModel.folder.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    val noOverlay = navigator.openState.overlay == null
    val at = place
    val server = (saved as? SavedServers.Readable)?.servers?.firstOrNull { it.id == at?.serverId }

    var entered by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!entered) {
            operations.clearSelection()
            viewModel.reloadServers()
        }
        entered = true
    }
    LaunchedEffect(at) { if (entered) operations.clearSelection() }
    Messages(viewModel, operations, snackbars)

    Box(modifier.fillMaxSize()) {
        if (at == null || server == null) {
            ServerListScreen(
                saved = saved,
                compact = compact,
                onConnect = { viewModel.connect(it.id) },
                onAdd = viewModel::startAdding,
                onEdit = viewModel::startEditing,
                onRemove = viewModel::remove,
                onStartOver = viewModel::startOver,
            )
        } else {
            FolderScreen(
                title = at.path.name.ifEmpty { server.name },
                location = (listOf(server.name) + at.path.segments.dropLast(1)).joinToString(" / ").takeUnless { at.path.isRoot },
                folder = folder,
                sourceOf = { viewModel.sourceOf(at, it) },
                gridState = viewModel.gridStateOf(at),
                compact = compact,
                openRequest = navigator.openState.current,
                operations = operations,
                actions = folderActions(at, server, folder, viewModel, operations, navigator, snackbars),
            )
        }
        SnackbarHost(snackbars, Modifier.align(Alignment.BottomCenter))
    }
    Back(enabled = noOverlay, inFolder = at != null && server != null, operations = operations, onUp = viewModel::up)

    draft?.let {
        ServerDialog(draft = it, onChange = viewModel::changeDraft, onSave = viewModel::saveDraft, onDismiss = viewModel::dropDraft)
    }
    PropertiesHost(operations)
    ConflictHost(operations)
}

@Composable
private fun Back(enabled: Boolean, inFolder: Boolean, operations: OperationViewModel, onUp: () -> Unit) {
    val selecting by operations.selectionMode.collectAsStateWithLifecycle()
    BackHandler(enabled = enabled && (selecting || inFolder)) { if (selecting) operations.clearSelection() else onUp() }
}

@Composable
private fun folderActions(
    at: Place,
    server: RemoteServer,
    folder: FolderState,
    viewModel: NetworkViewModel,
    operations: OperationViewModel,
    navigator: ExtensionNavigator,
    snackbars: SnackbarHostState,
): FolderActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val handoff = rememberFileHandoff()
    val permission = rememberStoragePermissionState()
    val entries = (folder as? FolderState.Shown)?.entries.orEmpty()

    fun open(entry: RemoteEntry) {
        val source = viewModel.sourceOf(at, entry) ?: return
        val request = OpenRequest.File(source)
        val archive = viewModel.isArchive(entry)
        scope.launch {
            when {
                request.kind == ViewerKind.UNSUPPORTED && !archive -> snackbars.showSnackbar(context.getString(R.string.feature_network_unsupported))
                request.kind in readWithoutACopy -> navigator.open(request, entries.playedWith(request.kind) { viewModel.sourceOf(at, it) })
                else -> {
                    val room = viewModel.roomToOpen(entry.sizeBytes)
                    if (room is Room.Short) return@launch snackbars.say(context, room)
                    if (request.kind == ViewerKind.UNSUPPORTED) navigator.browse(source) else navigator.open(request, entries.playedWith(request.kind) { viewModel.sourceOf(at, it) })
                    if (entry.sizeBytes > LARGE_COPY_BYTES) snackbars.showSnackbar(context.getString(R.string.feature_network_copied_first))
                }
            }
        }
    }

    fun download(sources: List<FileOperationSource>) {
        if (!permission.granted) return permission.request()
        val bytes = entries.filter { entry -> viewModel.sourceOf(at, entry)?.let(sources::contains) == true }.totalBytes()
        scope.launch {
            when (val room = viewModel.roomToDownload(bytes)) {
                is Room.Short -> snackbars.say(context, room)
                is Room.Enough -> viewModel.download(operations, sources, room)
            }
        }
    }

    return FolderActions(
        onUp = viewModel::up,
        onRefresh = viewModel::refresh,
        onEditServer = { viewModel.startEditing(server) },
        onEnter = viewModel::enter,
        onOpen = ::open,
        onDownload = ::download,
        onShare = { sources -> scope.launch { handoff.share(sources) } },
    )
}

private fun List<RemoteEntry>.playedWith(kind: ViewerKind, sourceOf: (RemoteEntry) -> FileOperationSource?): List<OpenRequest> =
    filter { !it.isFolder && ViewerKind.of(it.name) == kind }.mapNotNull(sourceOf).map { OpenRequest.File(it) }

private suspend fun SnackbarHostState.say(context: Context, room: Room.Short) {
    showSnackbar(
        context.getString(
            R.string.feature_network_no_room,
            Formatter.formatShortFileSize(context, room.neededBytes),
            Formatter.formatShortFileSize(context, room.bytes),
        ),
    )
}

@Composable
private fun Messages(viewModel: NetworkViewModel, operations: OperationViewModel, snackbars: SnackbarHostState) {
    val done by operations.message.collectAsStateWithLifecycle()
    LaunchedEffect(done) {
        snackbars.showSnackbar(done ?: return@LaunchedEffect)
        operations.consumeMessage()
    }
    val own by viewModel.message.collectAsStateWithLifecycle()
    val text = own?.let { stringResource(it) }
    LaunchedEffect(text) {
        snackbars.showSnackbar(text ?: return@LaunchedEffect)
        viewModel.consumeMessage()
    }
}

@Composable
private fun ConflictHost(operations: OperationViewModel) {
    val conflict by operations.conflict.collectAsStateWithLifecycle()
    var applyRemaining by rememberSaveable { mutableStateOf(false) }
    conflict?.let { source ->
        ConflictDialog(
            name = source.name,
            applyRemaining = applyRemaining,
            onApplyRemainingChange = { applyRemaining = it },
            onSkip = { operations.resolveConflict(ConflictPolicy.SKIP, applyRemaining) },
            onAutoRename = { operations.resolveConflict(ConflictPolicy.AUTO_RENAME, applyRemaining) },
            onReplace = { operations.resolveConflict(ConflictPolicy.REPLACE, applyRemaining = false) },
            onCancel = operations::cancelConflict,
        )
    }
}
