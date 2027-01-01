package com.doggy.clip_manager.feature.cleanup

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.operation.OperationViewModel
import java.io.File

@Composable
internal fun DuplicatesRoute(
    viewModel: DuplicatesViewModel,
    operations: OperationViewModel,
    navigator: ExtensionNavigator,
    onOpen: (File) -> Unit,
    compact: Boolean,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val refreshTick by operations.refreshTick.collectAsStateWithLifecycle()
    val resources = LocalContext.current.resources
    val activity = LocalActivity.current

    DisposableEffect(viewModel) {
        onDispose {
            if (activity?.isChangingConfigurations == true) return@onDispose
            viewModel.stopScan()
            if (!navigator.isFullscreen) viewModel.unmarkAll()
        }
    }
    LifecycleResumeEffect(refreshTick) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    BackHandler(enabled = navigator.openState.overlay == null) { if (state.doomed.isEmpty()) viewModel.close() else viewModel.unmarkAll() }

    DuplicatesScreen(
        state = state,
        onBack = viewModel::close,
        onScan = viewModel::scan,
        onStop = viewModel::stopScan,
        onToggle = viewModel::toggle,
        onMarkAllButSuggested = viewModel::markAllButSuggested,
        onUnmarkAll = viewModel::unmarkAll,
        onDelete = { viewModel.deleteMarked(operations) { resources.getString(R.string.feature_cleanup_changed, it) } },
        onOpen = onOpen,
        folderOf = viewModel.places::folderOf,
        openFile = navigator.openState.current?.localFile,
        compact = compact,
        gridState = viewModel.gridState,
    )
}
