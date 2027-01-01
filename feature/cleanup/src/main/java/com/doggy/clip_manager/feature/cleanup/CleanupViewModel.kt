package com.doggy.clip_manager.feature.cleanup

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.repository.FileRepository
import com.doggy.clip_manager.core.data.repository.StoredFileRepository
import com.doggy.clip_manager.core.model.StoredFileOrder
import com.doggy.clip_manager.core.model.StoredFileQuery
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val KEY_ONLY = "cleanup.only"

@HiltViewModel
internal class CleanupViewModel @Inject constructor(
    private val storedFiles: StoredFileRepository,
    files: FileRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    val places = Places(files.rootDir, files.removableVolumes)
    val gridState = LazyGridState()
    val only: StateFlow<StorageType?> = savedState.getStateFlow(KEY_ONLY, null)

    private val _report = MutableStateFlow<ReportState>(ReportState.Loading)
    val report: StateFlow<ReportState> = _report.asStateFlow()
    private var loading: Job? = null

    fun showOnly(type: StorageType?) {
        savedState[KEY_ONLY] = type
    }

    fun retry() {
        _report.value = ReportState.Loading
        reload()
    }

    fun reload() {
        loading?.cancel()
        loading = viewModelScope.launch(Dispatchers.Default) {
            _report.value = storedFiles.find(StoredFileQuery(StoredFileOrder.LARGEST))
                .fold({ ReportState.Ready(StorageReport.of(it)) }, { ReportState.Failed })
        }
    }
}
