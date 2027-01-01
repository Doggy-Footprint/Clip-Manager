package com.doggy.clip_manager.feature.collections

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import com.doggy.clip_manager.core.handoff.rememberFileHandoff
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.ConflictDialog
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.operation.PropertiesHost
import com.doggy.clip_manager.core.operation.ZipNameDialog
import com.doggy.clip_manager.core.ui.LocalThumbnailLoader
import com.doggy.clip_manager.core.ui.rememberStoragePermissionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun CollectionsRoute(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    navigator: ExtensionNavigator = LocalExtensionNavigator.current,
    viewModel: CollectionsViewModel = hiltViewModel(),
    operations: OperationViewModel = hiltViewModel(),
) {
    val permission = rememberStoragePermissionState()
    val shelf by viewModel.shelf.collectAsStateWithLifecycle()
    val volumes by viewModel.volumes.collectAsStateWithLifecycle()
    val refreshTick by operations.refreshTick.collectAsStateWithLifecycle()
    val selectionMode by operations.selectionMode.collectAsStateWithLifecycle()
    val selected by operations.selected.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val handoff = rememberFileHandoff()
    val otherThumbnails = LocalThumbnailLoader.current
    val thumbnails = remember(viewModel, otherThumbnails) { viewModel.covers.orElse(otherThumbnails) }
    var zipName by rememberSaveable { mutableStateOf<String?>(null) }
    val collectionName = stringResource(shelf.collection.label)

    var entered by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!entered) operations.clearSelection()
        entered = true
    }
    LifecycleResumeEffect(permission.granted, refreshTick, volumes) {
        if (permission.granted) viewModel.reload()
        onPauseOrDispose {}
    }
    LaunchedEffect(shelf, selected) {
        if (shelf.contents == Contents.Loading) return@LaunchedEffect
        val visible = shelf.files.mapTo(HashSet<FileOperationSource>()) { it.source }
        val remaining = selected.filter { it in visible }
        when {
            visible.isEmpty() -> operations.clearSelection()
            remaining.size == selected.size -> Unit
            remaining.isEmpty() -> operations.clearSelection()
            else -> operations.selectAll(remaining)
        }
    }
    BackHandler(enabled = selectionMode && navigator.openState.overlay == null) { operations.clearSelection() }
    OperationMessages(operations, snackbars)

    Box(modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalThumbnailLoader provides thumbnails) {
            CollectionsScreen(
                shelf = shelf,
                onShow = viewModel::show,
                permissionGranted = permission.granted,
                onRequestPermission = permission::request,
                onRetry = viewModel::reload,
                openRequest = navigator.openState.current,
                onOpen = { file ->
                    val request = file.request
                    when {
                        request != null -> navigator.open(request, shelf.files.mapNotNull { it.request })
                        file.isArchive -> navigator.browse(file.source)
                        else -> scope.launch { handoff.openWith(file.source) }
                    }
                },
                onOpenFolder = { file -> file.file.parentFile?.let { navigator.browse(FileOperationSource.Local(it)) } },
                onZip = {
                    val base = selected.singleOrNull()?.let { zipBaseOf(it.name, isDirectory = false) } ?: collectionName
                    scope.launch { zipName = withContext(Dispatchers.IO) { suggestZipName(base, viewModel.root) } }
                },
                operations = operations,
                compact = compact,
                gridState = viewModel.gridStateOf(shelf.collection),
            )
        }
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

@Composable
private fun OperationMessages(operations: OperationViewModel, snackbars: SnackbarHostState) {
    val message by operations.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) {
        snackbars.showSnackbar(message ?: return@LaunchedEffect)
        operations.consumeMessage()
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
