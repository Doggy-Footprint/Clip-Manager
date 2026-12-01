package com.doggy.clip_manager.feature.browser

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.ui.rememberStoragePermissionState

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
