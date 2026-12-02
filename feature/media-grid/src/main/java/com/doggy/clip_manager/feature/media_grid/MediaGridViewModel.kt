package com.doggy.clip_manager.feature.media_grid

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.media.MediaRepository
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MediaQuery
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.ui.rememberStoragePermissionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

sealed interface MediaGridUiState {
    data object Loading : MediaGridUiState

    data class Success(val entries: List<MediaEntry>) : MediaGridUiState
}

@HiltViewModel
class MediaGridViewModel @Inject constructor(
    private val mediaRepository: MediaRepository,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val kind = MutableStateFlow(MediaKind.VIDEO)
    private val reloadCount = MutableStateFlow(0)

    val selectedUri: StateFlow<String?> = savedStateHandle.getStateFlow(KEY_SELECTED_URI, null)

    val treatAsPathless: StateFlow<Boolean> = savedStateHandle.getStateFlow(KEY_TREAT_AS_PATHLESS, false)

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<MediaGridUiState> = combine(kind, reloadCount) { kind, _ -> kind }
        .mapLatest { kind ->
            MediaGridUiState.Success(mediaRepository.query(MediaQuery(setOf(kind))))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MediaGridUiState.Loading)

    fun setKind(newKind: MediaKind) {
        kind.value = newKind
    }

    fun reload() {
        reloadCount.value++
    }

    fun select(uri: String) {
        savedStateHandle[KEY_SELECTED_URI] = uri
    }

    fun setTreatAsPathless(enabled: Boolean) {
        savedStateHandle[KEY_TREAT_AS_PATHLESS] = enabled
    }
}

private const val KEY_SELECTED_URI = "mediaGrid.selectedUri"
private const val KEY_TREAT_AS_PATHLESS = "mediaGrid.treatAsPathless"

@Composable
fun MediaGridRoute(
    kind: MediaKind,
    modifier: Modifier = Modifier,
    selectedUri: String? = null,
    treatAsPathless: Boolean = false,
    navigator: ExtensionNavigator = LocalExtensionNavigator.current,
    viewModel: MediaGridViewModel = hiltViewModel(),
    operations: OperationViewModel = hiltViewModel(),
) {
    val permission = rememberStoragePermissionState()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val refreshTick by operations.refreshTick.collectAsStateWithLifecycle()
    val message by operations.message.collectAsStateWithLifecycle()
    val selectionMode by operations.selectionMode.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(enabled = selectionMode && navigator.openState.overlay == null) { operations.clearSelection() }

    LaunchedEffect(kind) { viewModel.setKind(kind) }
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

    val effectiveUiState = (uiState as? MediaGridUiState.Success)?.let { success ->
        if (treatAsPathless) MediaGridUiState.Success(success.entries.map { it.copy(filePath = null) }) else success
    } ?: uiState

    Box(modifier.fillMaxSize()) {
        MediaGridScreen(
            uiState = effectiveUiState,
            permissionGranted = permission.granted,
            onRequestPermission = permission::request,
            onEntryClick = { entry ->
                viewModel.select(entry.uri)
                val shown = (effectiveUiState as? MediaGridUiState.Success)?.entries.orEmpty()
                val requests = shown.associateWith(MediaEntry::openRequest)
                navigator.open(requests.getValue(entry), requests.values.toList())
            },
            modifier = Modifier.fillMaxSize(),
            selectedUri = selectedUri,
            operations = operations,
        )
        SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }
}
