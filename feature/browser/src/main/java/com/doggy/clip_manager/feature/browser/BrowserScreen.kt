package com.doggy.clip_manager.feature.browser

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.data.ListingOptions
import com.doggy.clip_manager.core.data.operation.ConflictPolicy
import com.doggy.clip_manager.core.designsystem.component.ClipTopAppBar
import com.doggy.clip_manager.core.designsystem.component.EmptyState
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.ConflictDialog
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.operation.PasteBar
import com.doggy.clip_manager.core.operation.PropertiesHost
import com.doggy.clip_manager.core.operation.SelectionBottomBar
import com.doggy.clip_manager.core.operation.SelectionTopBar
import com.doggy.clip_manager.core.ui.LocalThumbnailLoader
import com.doggy.clip_manager.core.ui.ThumbnailLoader
import com.doggy.clip_manager.core.ui.rememberStoragePermissionState
import java.io.File

internal fun isArchiveName(name: String): Boolean {
    val lower = name.lowercase()
    return lower.endsWith(".zip") || lower.endsWith(".cbz") || lower.endsWith(".7z") ||
        lower.endsWith(".tar") || lower.endsWith(".tar.gz") || lower.endsWith(".tgz") || lower.endsWith(".tar.xz")
}

@Composable
fun BrowserScreenRoute(
    onOpenVideo: (String) -> Unit,
    modifier: Modifier = Modifier,
    selectedPath: String? = null,
    compact: Boolean = false,
    onOpenViewer: (FileOperationSource) -> Unit = {},
    viewModel: BrowserViewModel = hiltViewModel(),
    operations: OperationViewModel = hiltViewModel(),
) {
    val permission = rememberStoragePermissionState()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val passwordRequest by viewModel.passwordRequest.collectAsStateWithLifecycle()
    val passwordError by viewModel.passwordError.collectAsStateWithLifecycle()
    val archiveError by viewModel.archiveError.collectAsStateWithLifecycle()
    val refreshTick by operations.refreshTick.collectAsStateWithLifecycle()
    val message by operations.message.collectAsStateWithLifecycle()
    val undoableTrash by operations.undoableTrash.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val trashedText = stringResource(R.string.feature_browser_trashed, undoableTrash.size)
    val undoLabel = stringResource(R.string.feature_browser_undo)

    LaunchedEffect(permission.granted) {
        if (permission.granted) viewModel.reload()
    }
    LaunchedEffect(refreshTick) {
        if (refreshTick > 0) viewModel.reload()
    }
    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(text)
        operations.consumeMessage()
    }
    LaunchedEffect(undoableTrash) {
        if (undoableTrash.isEmpty()) return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(trashedText, actionLabel = undoLabel, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) operations.undoTrash(undoableTrash) else operations.consumeUndoableTrash()
    }
    val isAtRoot = (uiState as? BrowserUiState.Success)?.isAtRoot ?: true
    BackHandler(enabled = permission.granted && !isAtRoot) { viewModel.navigateUp() }

    Box(modifier.fillMaxSize()) {
        BrowserScreen(
            uiState = uiState,
            modifier = Modifier.fillMaxSize(),
            selectedPath = selectedPath,
            compact = compact,
            permissionGranted = permission.granted,
            onRequestPermission = permission::request,
            onEntryClick = { entry ->
                val success = uiState as? BrowserUiState.Success
                when {
                    entry.isDirectory -> viewModel.open(entry)
                    success?.archive != null -> {
                        val path = entry.file.path.removePrefix(success.archive.archive.path).trim('/')
                        onOpenViewer(FileOperationSource.Archived(success.archive.archive, path, success.archive.password))
                    }
                    entry.isVideo -> onOpenVideo(entry.file.absolutePath)
                    ViewerKind.of(entry.file.name) != ViewerKind.UNSUPPORTED -> onOpenViewer(FileOperationSource.Local(entry.file))
                    isArchiveName(entry.file.name) -> viewModel.openArchive(entry.file)
                }
            },
            onOpenAsFolder = { entry -> viewModel.openArchive(entry.file) },
            onNavigateUp = { viewModel.navigateUp() },
            operations = operations,
            onOptionsChange = viewModel::setOptions,
        )
        SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }

    if (passwordRequest != null) {
        var input by remember(passwordRequest) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { viewModel.cancelArchivePassword() },
            title = { Text("암호") },
            text = {
                Column {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                    )
                    if (passwordError) Text("암호가 올바르지 않습니다")
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.submitArchivePassword(input.toCharArray()) }) { Text("확인") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.cancelArchivePassword() }) { Text("취소") }
            },
        )
    }
    if (archiveError != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissArchiveError() },
            title = { Text("압축을 열 수 없습니다") },
            text = { Text(archiveError.orEmpty()) },
            confirmButton = { TextButton(onClick = { viewModel.dismissArchiveError() }) { Text("확인") } },
        )
    }
}

@Composable
internal fun BrowserScreen(
    uiState: BrowserUiState,
    permissionGranted: Boolean,
    onRequestPermission: () -> Unit,
    onEntryClick: (FileEntry) -> Unit,
    onNavigateUp: () -> Unit,
    modifier: Modifier = Modifier,
    selectedPath: String? = null,
    compact: Boolean = false,
    operations: OperationViewModel? = null,
    onOpenAsFolder: (FileEntry) -> Unit = {},
    thumbnailLoader: ThumbnailLoader = LocalThumbnailLoader.current,
    onOptionsChange: ((ListingOptions) -> Unit)? = null,
) {
    val success = uiState as? BrowserUiState.Success

    DisposableEffect(Unit) { onDispose { operations?.leaveScreen() } }
    LaunchedEffect(success?.currentDir, success?.archive?.path) { operations?.leaveScreen() }

    val selectionMode = operations?.selectionMode?.collectAsStateWithLifecycle()?.value ?: false
    val selected = operations?.selected?.collectAsStateWithLifecycle()?.value ?: emptyList()
    val staged = operations?.staged?.collectAsStateWithLifecycle()?.value ?: emptyList()
    val conflict = operations?.conflict?.collectAsStateWithLifecycle()?.value
    var applyRemaining by remember { mutableStateOf(false) }
    var nameRequest by remember { mutableStateOf<NameRequest?>(null) }

    fun sourceOf(entry: FileEntry): FileOperationSource {
        val archive = success?.archive
        return if (archive != null) {
            FileOperationSource.Archived(archive.archive, entry.file.path.removePrefix(archive.archive.path).trim('/'), archive.password)
        } else {
            FileOperationSource.Local(entry.file)
        }
    }

    Column(modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onOptionsChange != null && success != null && permissionGranted && !compact && !selectionMode) {
                BrowserActions(
                    options = success.options,
                    onOptionsChange = onOptionsChange,
                    onNewFolder = if (operations != null && success.archive == null) {
                        { nameRequest = NameRequest.NewFolder(success.currentDir) }
                    } else {
                        null
                    },
                )
            }
            if (operations != null) {
                SelectionTopBar(
                    selectionMode = selectionMode,
                    count = selected.size,
                    onSelect = { operations.enterSelection() },
                    onExit = { operations.clearSelection() },
                    modifier = Modifier.weight(1f),
                    onSelectAll = success?.let { listed -> { operations.selectAll(listed.entries.map(::sourceOf)) } },
                )
            }
        }
        if (compact) {
            if (permissionGranted && success != null && !success.isAtRoot) {
                IconButton(onClick = onNavigateUp, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Icon(ClipIcons.ArrowBack, contentDescription = null)
                }
            }
        } else ClipTopAppBar(
            title = success?.archive?.let { archive ->
                if (archive.path.isEmpty()) archive.archive.name else "${archive.archive.name}/${archive.path}"
            } ?: success?.takeUnless { it.isAtRoot }?.currentDir?.name
                ?: stringResource(R.string.feature_browser_title),
            subtitle = success?.archive?.archive?.absolutePath?.takeIf { permissionGranted }
                ?: success?.currentDir?.absolutePath?.takeIf { permissionGranted },
            onNavigateUp = if (permissionGranted && success != null && !success.isAtRoot) onNavigateUp else null,
        )
        Box(Modifier.weight(1f)) {
            when {
                compact && (!permissionGranted || success == null || success.entries.isEmpty()) -> Unit
                !permissionGranted -> EmptyState(
                    icon = ClipIcons.Lock,
                    title = stringResource(R.string.feature_browser_permission_title),
                    body = stringResource(R.string.feature_browser_permission_body),
                    actionLabel = stringResource(R.string.feature_browser_permission_action),
                    onAction = onRequestPermission,
                )
                success == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                success.entries.isEmpty() -> EmptyState(
                    icon = ClipIcons.FolderOpen,
                    title = stringResource(R.string.feature_browser_empty_title),
                )
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(success.entries, key = { it.file.absolutePath }) { entry ->
                        val entrySelected = entry.file.absolutePath == selectedPath ||
                            (operations != null && selected.contains(sourceOf(entry)))
                        val onClick = {
                            if (operations != null && selectionMode) operations.toggle(sourceOf(entry)) else onEntryClick(entry)
                        }
                        val onLongClick = { operations?.beginSelection(sourceOf(entry)) ?: Unit }
                        val openAsFolder: (() -> Unit)? = if (success.archive == null && isArchiveName(entry.file.name)) {
                            { onOpenAsFolder(entry) }
                        } else {
                            null
                        }
                        val rename: (() -> Unit)? = if (success.archive == null) {
                            { nameRequest = NameRequest.Rename(entry) }
                        } else {
                            null
                        }
                        if (compact) {
                            CompactFileCell(
                                entry = entry,
                                selected = entrySelected,
                                onClick = onClick,
                                operations = operations,
                                source = sourceOf(entry),
                                onOpenAsFolder = openAsFolder,
                                thumbnailLoader = thumbnailLoader,
                                onRename = rename,
                            )
                            return@items
                        }
                        FileRow(
                            entry = entry,
                            selected = entrySelected,
                            onClick = onClick,
                            onLongClick = onLongClick,
                            operations = operations,
                            source = sourceOf(entry),
                            onOpenAsFolder = openAsFolder,
                            thumbnailLoader = thumbnailLoader,
                            showHidden = success.options.showHidden,
                            onRename = rename,
                        )
                        HorizontalDivider(modifier = Modifier.padding(start = dimensionResource(R.dimen.feature_browser_divider_inset)))
                    }
                }
            }
        }
        if (operations != null) {
            if (selectionMode) {
                SelectionBottomBar(
                    enabled = selected.isNotEmpty(),
                    onCopy = { operations.stage(move = false) },
                    onMove = { operations.stage(move = true) },
                    onZip = {
                        val dir = success?.currentDir ?: File(".")
                        operations.zip(selected, File(dir, "archive_${System.currentTimeMillis()}.zip"))
                    },
                    onDelete = { operations.delete(selected, offerUndo = true) },
                    onInfo = { operations.showProperties(selected) },
                )
            }
            val canPasteHere = success?.archive?.readOnly != true
            if (staged.isNotEmpty() && canPasteHere && success != null) {
                PasteBar(onPaste = { operations.paste(success.currentDestination()) })
            }
        }
    }

    if (operations != null) PropertiesHost(operations)

    val request = nameRequest
    if (operations != null && request != null) {
        NameDialog(
            request = request,
            onSubmit = { name ->
                when (request) {
                    is NameRequest.Rename -> operations.rename(request.entry.file, name)
                    is NameRequest.NewFolder -> operations.createFolder(request.parent, name)
                }
            },
            onDismiss = { nameRequest = null },
        )
    }

    val conflictSource = conflict
    if (operations != null && conflictSource != null) {
        ConflictDialog(
            name = conflictName(conflictSource),
            applyRemaining = applyRemaining,
            onApplyRemainingChange = { applyRemaining = it },
            onSkip = { operations.resolveConflict(ConflictPolicy.SKIP, applyRemaining) },
            onAutoRename = { operations.resolveConflict(ConflictPolicy.AUTO_RENAME, applyRemaining) },
            onReplace = { operations.resolveConflict(ConflictPolicy.REPLACE, false) },
            onCancel = { operations.cancelConflict() },
        )
    }
}

private fun conflictName(source: FileOperationSource): String = when (source) {
    is FileOperationSource.Local -> source.file.name
    is FileOperationSource.Content -> source.name
    is FileOperationSource.Archived -> source.path.substringAfterLast('/')
}
