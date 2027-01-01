package com.doggy.clip_manager.feature.favorites

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.data.operation.ConflictPolicy
import com.doggy.clip_manager.core.data.operation.suggestZipName
import com.doggy.clip_manager.core.data.operation.zipBaseOf
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.ConflictDialog
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.operation.PropertiesHost
import com.doggy.clip_manager.core.operation.ZipNameDialog
import com.doggy.clip_manager.core.ui.rememberStoragePermissionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun FavoritesRoute(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    navigator: ExtensionNavigator = LocalExtensionNavigator.current,
    viewModel: FavoritesViewModel = hiltViewModel(),
    operations: OperationViewModel = hiltViewModel(),
) {
    val permission = rememberStoragePermissionState()
    val shelf by viewModel.shelf.collectAsStateWithLifecycle()
    val refreshTick by operations.refreshTick.collectAsStateWithLifecycle()
    val selectionMode by operations.selectionMode.collectAsStateWithLifecycle()
    val selected by operations.selected.collectAsStateWithLifecycle()
    val shown = shelf?.shown.orEmpty()
    val snackbars = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var zipName by rememberSaveable { mutableStateOf<String?>(null) }
    val tabName = stringResource(R.string.feature_favorites_tab)

    var entered by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!entered) {
            operations.clearSelection()
            viewModel.forgetRemoved()
        }
        entered = true
    }
    LifecycleResumeEffect(permission.granted, refreshTick) {
        if (permission.granted) viewModel.reload()
        onPauseOrDispose {}
    }
    LaunchedEffect(shelf, selected) {
        val visible = shelf?.shown?.mapTo(HashSet()) { it.source } ?: return@LaunchedEffect
        val remaining = selected.filter { it in visible }
        when {
            remaining.size == selected.size -> Unit
            remaining.isEmpty() -> operations.clearSelection()
            else -> operations.selectAll(remaining)
        }
    }
    BackHandler(enabled = selectionMode && navigator.openState.overlay == null) { operations.clearSelection() }
    OperationMessages(operations, snackbars)
    RemovedMessage(viewModel, snackbars)

    Box(modifier.fillMaxSize()) {
        FavoritesScreen(
            shelf = shelf,
            onShowOnly = viewModel::showOnly,
            permissionGranted = permission.granted,
            onRequestPermission = permission::request,
            openRequest = navigator.openState.current,
            onOpen = { item ->
                when (item) {
                    is FavoriteItem.Folder -> navigator.browse(item.source)
                    is FavoriteItem.Media -> {
                        val lockedIn = item.archive?.takeIf { item.locked }
                        if (lockedIn != null) navigator.browse(FileOperationSource.Local(lockedIn)) else navigator.open(item.request, shown.playedWith(item))
                    }
                }
            },
            onUnfavorite = viewModel::unfavorite,
            onZip = {
                val single = shown.singleOrNull { it.source == selected.singleOrNull() }
                val base = single?.let { zipBaseOf(it.file.name, isDirectory = it is FavoriteItem.Folder) } ?: tabName
                scope.launch { zipName = withContext(Dispatchers.IO) { suggestZipName(base, viewModel.root) } }
            },
            operations = operations,
            compact = compact,
            gridState = viewModel.gridStateOf(shelf?.only),
        )
        SnackbarHost(snackbars, Modifier.align(Alignment.BottomCenter))
    }

    PropertiesHost(operations)
    zipName?.let { name ->
        ZipNameDialog(
            dir = viewModel.root,
            initialName = name,
            onSubmit = { operations.zip(selected, viewModel.root, it) },
            onDismiss = { zipName = null },
        )
    }
    ConflictHost(operations)
}

private fun List<FavoriteItem>.playedWith(item: FavoriteItem.Media): List<OpenRequest> {
    val sameKind = filterIsInstance<FavoriteItem.Media>().filter { it.section == item.section && !it.locked }
    val archives = sameKind.mapNotNull { it.archive }.toSet()
    return sameKind.filterNot { it.file in archives }.map { it.request }
}

@Composable
private fun OperationMessages(operations: OperationViewModel, snackbars: SnackbarHostState) {
    val message by operations.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) {
        snackbars.showSnackbar(message ?: return@LaunchedEffect)
        operations.consumeMessage()
    }
}

@Composable
private fun RemovedMessage(viewModel: FavoritesViewModel, snackbars: SnackbarHostState) {
    val removed by viewModel.removed.collectAsStateWithLifecycle()
    val text = stringResource(R.string.feature_favorites_removed, removed.size)
    val undo = stringResource(R.string.feature_favorites_undo)
    LaunchedEffect(removed) {
        if (removed.isEmpty()) return@LaunchedEffect
        when (snackbars.showSnackbar(text, actionLabel = undo, duration = SnackbarDuration.Long)) {
            SnackbarResult.ActionPerformed -> viewModel.undo()
            SnackbarResult.Dismissed -> viewModel.forgetRemoved()
        }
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
