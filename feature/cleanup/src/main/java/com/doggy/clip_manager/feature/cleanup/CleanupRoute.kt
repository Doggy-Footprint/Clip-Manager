package com.doggy.clip_manager.feature.cleanup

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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.handoff.rememberFileHandoff
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.ui.rememberStoragePermissionState
import java.io.File
import kotlinx.coroutines.launch

@Composable
internal fun CleanupRoute(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    navigator: ExtensionNavigator = LocalExtensionNavigator.current,
    viewModel: CleanupViewModel = hiltViewModel(),
    duplicates: DuplicatesViewModel = hiltViewModel(),
    operations: OperationViewModel = hiltViewModel(),
) {
    val permission = rememberStoragePermissionState()
    val refreshTick by operations.refreshTick.collectAsStateWithLifecycle()
    val duplicatesOpen by duplicates.isOpen.collectAsStateWithLifecycle()
    val open = rememberOpenFile(navigator)

    var entered by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!entered) operations.clearSelection()
        entered = true
    }
    LifecycleResumeEffect(permission.granted, refreshTick) {
        if (permission.granted) viewModel.reload()
        onPauseOrDispose {}
    }

    Box(modifier.fillMaxSize()) {
        if (duplicatesOpen && permission.granted) {
            DuplicatesRoute(duplicates, operations, navigator, onOpen = { open(it, emptyList()) }, compact)
        } else {
            LargeFilesRoute(
                viewModel = viewModel,
                operations = operations,
                permissionGranted = permission.granted,
                onRequestPermission = permission::request,
                navigator = navigator,
                onOpen = open,
                compact = compact,
            ) {
                val found by duplicates.state.collectAsStateWithLifecycle()
                DuplicatesEntry(found, compact) {
                    operations.clearSelection()
                    duplicates.open()
                }
            }
        }
        OperationMessages(operations, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun rememberOpenFile(navigator: ExtensionNavigator): (File, List<File>) -> Unit {
    val handoff = rememberFileHandoff()
    val scope = rememberCoroutineScope()
    return { file, shown ->
        when (val opening = openingOf(file)) {
            is Opening.InViewer -> navigator.open(opening.request, shown.mapNotNull { (openingOf(it) as? Opening.InViewer)?.request })
            Opening.AsFolder -> navigator.browse(FileOperationSource.Local(file))
            Opening.InAnotherApp -> scope.launch { handoff.openWith(FileOperationSource.Local(file)) }
        }
    }
}

@Composable
private fun LargeFilesRoute(
    viewModel: CleanupViewModel,
    operations: OperationViewModel,
    permissionGranted: Boolean,
    onRequestPermission: () -> Unit,
    navigator: ExtensionNavigator,
    onOpen: (File, List<File>) -> Unit,
    compact: Boolean,
    duplicatesEntry: @Composable () -> Unit,
) {
    val state by viewModel.report.collectAsStateWithLifecycle()
    val only by viewModel.only.collectAsStateWithLifecycle()
    val selectionMode by operations.selectionMode.collectAsStateWithLifecycle()

    SelectionFollowsTheList(state, only, operations)
    BackHandler(enabled = selectionMode && navigator.openState.overlay == null) { operations.clearSelection() }
    CleanupScreen(
        state = state,
        only = only,
        onShowOnly = viewModel::showOnly,
        onRetry = viewModel::retry,
        permissionGranted = permissionGranted,
        onRequestPermission = onRequestPermission,
        openFile = navigator.openState.current?.localFile,
        onOpen = { stored, shown -> onOpen(stored.file, shown.map { it.file }) },
        folderOf = viewModel.places::folderOf,
        operations = operations,
        compact = compact,
        gridState = viewModel.gridState,
        duplicatesEntry = duplicatesEntry,
    )
}

@Composable
private fun SelectionFollowsTheList(state: ReportState, only: StorageType?, operations: OperationViewModel) {
    val selected by operations.selected.collectAsStateWithLifecycle()
    LaunchedEffect(state, only, selected) {
        val report = (state as? ReportState.Ready)?.report ?: return@LaunchedEffect
        val shown = report.largeFiles(only).shown.mapTo(HashSet()) { it.source }
        val remaining = selected.filter { it in shown }
        when {
            remaining.size == selected.size -> Unit
            remaining.isEmpty() -> operations.clearSelection()
            else -> operations.selectAll(remaining)
        }
    }
}

@Composable
private fun OperationMessages(operations: OperationViewModel, modifier: Modifier) {
    val snackbars = remember { SnackbarHostState() }
    val message by operations.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) {
        snackbars.showSnackbar(message ?: return@LaunchedEffect)
        operations.consumeMessage()
    }
    SnackbarHost(snackbars, modifier)
}
