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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.handoff.rememberFileHandoff
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.ui.rememberStoragePermissionState
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ARCHIVE_OPENING_NOTICE_DELAY = 400.milliseconds

@Composable
fun BrowserScreenRoute(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    navigator: ExtensionNavigator = LocalExtensionNavigator.current,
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
    val created by operations.created.collectAsStateWithLifecycle()
    val search by viewModel.search.collectAsStateWithLifecycle()
    val selectionMode by operations.selectionMode.collectAsStateWithLifecycle()
    val favoriteFolders by viewModel.favoriteFolders.collectAsStateWithLifecycle()
    val favoritePaths by viewModel.favorites.paths.collectAsStateWithLifecycle()
    val unreadable by viewModel.favorites.unreadable.collectAsStateWithLifecycle()
    val unreadableText = unreadable?.let { stringResource(R.string.feature_browser_favorite_failed, it.name) }
    val spaces by viewModel.spaces.collectAsStateWithLifecycle()
    val lostVolume by viewModel.lostVolume.collectAsStateWithLifecycle()
    val lostVolumeText = lostVolume?.let { stringResource(R.string.feature_browser_volume_lost, it.label) }
    val missingFolder by viewModel.missingFolder.collectAsStateWithLifecycle()
    val missingFolderText = missingFolder?.let { stringResource(R.string.feature_browser_folder_missing, it.name) }
    val openingArchive by viewModel.openingArchive.collectAsStateWithLifecycle()
    val openingArchiveText = openingArchive?.let { stringResource(R.string.feature_browser_archive_opening, it.source.name) }
    val cancelOpeningLabel = stringResource(R.string.feature_browser_archive_opening_cancel)
    val snackbarHostState = remember { SnackbarHostState() }
    val trashedText = stringResource(R.string.feature_browser_trashed, undoableTrash.size)
    val undoLabel = stringResource(R.string.feature_browser_undo)
    var reveal by remember { mutableStateOf(emptySet<String>()) }
    val handoff = rememberFileHandoff()
    val scope = rememberCoroutineScope()

    val received = navigator.browsing
    LaunchedEffect(received) {
        viewModel.openReceived(received ?: return@LaunchedEffect)
        navigator.consumeBrowse()
    }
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
    LaunchedEffect(lostVolumeText) {
        val text = lostVolumeText ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(text)
        viewModel.consumeLostVolume()
    }
    LaunchedEffect(openingArchiveText) {
        val text = openingArchiveText ?: return@LaunchedEffect
        delay(ARCHIVE_OPENING_NOTICE_DELAY)
        val result = snackbarHostState.showSnackbar(text, actionLabel = cancelOpeningLabel, duration = SnackbarDuration.Indefinite)
        if (result == SnackbarResult.ActionPerformed) viewModel.cancelArchiveOpening()
    }
    LaunchedEffect(missingFolderText) {
        val text = missingFolderText ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(text)
        viewModel.consumeMissingFolder()
    }
    LaunchedEffect(unreadableText) {
        val text = unreadableText ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(text)
        viewModel.favorites.consumeUnreadable()
    }
    LaunchedEffect(undoableTrash) {
        if (undoableTrash.isEmpty()) return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(trashedText, actionLabel = undoLabel, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) {
            reveal = undoableTrash.map { File(it.originalParent, it.name).absolutePath }.toSet()
            operations.undoTrash(undoableTrash)
        } else {
            operations.consumeUndoableTrash()
        }
    }
    LaunchedEffect(created) {
        val file = created ?: return@LaunchedEffect
        reveal = setOf(file.absolutePath)
        operations.consumeCreated()
    }
    val isAtRoot = (uiState as? BrowserUiState.Success)?.isAtRoot ?: true
    val viewerOpen = navigator.openState.current != null
    BackHandler(enabled = permission.granted && !viewerOpen && (selectionMode || search != null || !isAtRoot)) {
        when {
            selectionMode -> operations.clearSelection()
            search != null -> viewModel.setSearch(null)
            else -> viewModel.navigateUp()
        }
    }

    Box(modifier.fillMaxSize()) {
        BrowserScreen(
            uiState = uiState,
            modifier = Modifier.fillMaxSize(),
            playingPath = navigator.openState.video,
            opened = when (val request = navigator.openState.current) {
                is OpenRequest.Video -> FileOperationSource.Local(File(request.path))
                is OpenRequest.File -> request.source
                is OpenRequest.Image, null -> null
            },
            compact = compact,
            permissionGranted = permission.granted,
            onRequestPermission = permission::request,
            onEntryClick = { entry ->
                val success = uiState as? BrowserUiState.Success
                val requests = openRequests(search?.results ?: success?.entries.orEmpty(), success?.archive)
                val request = requests[entry]
                val archive = success?.archive
                when {
                    entry.isDirectory -> viewModel.open(entry)
                    request != null -> navigator.open(request, requests.values.toList())
                    archive == null && isArchiveName(entry.file.name) -> viewModel.openArchive(entry.file)
                    else -> scope.launch { handoff.openWith(operationSource(entry, archive)) }
                }
            },
            onOpenAsFolder = { entry -> viewModel.openArchive(entry.file) },
            onNavigateUp = { viewModel.navigateUp() },
            operations = operations,
            onOptionsChange = viewModel::setOptions,
            onLayoutChange = viewModel::setLayout,
            reveal = reveal,
            onRevealed = { reveal = emptySet() },
            search = search,
            onSearchChange = viewModel::setSearch,
            onSearchFiltersChange = viewModel::setSearchFilters,
            onPlaceClick = viewModel::goTo,
            scrollMemory = viewModel.scrollMemory,
            nameRequests = viewModel.nameRequests,
            favorites = FavoriteControls(favoriteFolders, favoritePaths, viewModel.favorites::set),
            spaces = spaces,
            onOpenComic = { archive -> navigator.open(OpenRequest.File(archive.source, ViewerKind.CBZ, archive.password)) },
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
