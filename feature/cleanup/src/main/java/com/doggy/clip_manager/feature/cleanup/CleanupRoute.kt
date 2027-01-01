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
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.ui.rememberStoragePermissionState
import kotlinx.coroutines.launch

@Composable
internal fun CleanupRoute(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    navigator: ExtensionNavigator = LocalExtensionNavigator.current,
    viewModel: CleanupViewModel = hiltViewModel(),
    operations: OperationViewModel = hiltViewModel(),
) {
    val permission = rememberStoragePermissionState()
    val state by viewModel.report.collectAsStateWithLifecycle()
    val only by viewModel.only.collectAsStateWithLifecycle()
    val refreshTick by operations.refreshTick.collectAsStateWithLifecycle()
    val selectionMode by operations.selectionMode.collectAsStateWithLifecycle()
    val handoff = rememberFileHandoff()
    val scope = rememberCoroutineScope()

    var entered by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!entered) operations.clearSelection()
        entered = true
    }
    LifecycleResumeEffect(permission.granted, refreshTick) {
        if (permission.granted) viewModel.reload()
        onPauseOrDispose {}
    }
    SelectionFollowsTheList(state, only, operations)
    BackHandler(enabled = selectionMode && navigator.openState.overlay == null) { operations.clearSelection() }

    Box(modifier.fillMaxSize()) {
        CleanupScreen(
            state = state,
            only = only,
            onShowOnly = viewModel::showOnly,
            onRetry = viewModel::retry,
            permissionGranted = permission.granted,
            onRequestPermission = permission::request,
            openFile = navigator.openState.current?.localFile,
            onOpen = { stored, shown ->
                when (val opening = openingOf(stored.file)) {
                    is Opening.InViewer -> navigator.open(opening.request, shown.mapNotNull { (openingOf(it.file) as? Opening.InViewer)?.request })
                    Opening.AsFolder -> navigator.browse(stored.source)
                    Opening.InAnotherApp -> scope.launch { handoff.openWith(stored.source) }
                }
            },
            folderOf = viewModel.places::folderOf,
            operations = operations,
            compact = compact,
            gridState = viewModel.gridState,
        )
        OperationMessages(operations, Modifier.align(Alignment.BottomCenter))
    }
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
