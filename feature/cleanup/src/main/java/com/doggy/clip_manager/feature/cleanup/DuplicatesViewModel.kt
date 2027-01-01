package com.doggy.clip_manager.feature.cleanup

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.repository.FileRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val KEY_OPEN = "cleanup.duplicatesOpen"

@HiltViewModel
internal class DuplicatesViewModel @Inject constructor(
    private val scanner: DuplicateScanner,
    files: FileRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    val places = Places(files.rootDir, files.removableVolumes)
    val gridState = LazyGridState()
    val isOpen: StateFlow<Boolean> = savedState.getStateFlow(KEY_OPEN, false)

    private val _state = MutableStateFlow(DuplicatesState())
    val state: StateFlow<DuplicatesState> = _state.asStateFlow()

    private var scanning: Job? = null
    private var refreshing: Job? = null
    private var deleting: Job? = null

    fun open() {
        savedState[KEY_OPEN] = true
        if (_state.value.phase == ScanPhase.Idle) scan()
    }

    fun close() {
        savedState[KEY_OPEN] = false
    }

    fun scan(scope: ScanScope = _state.value.scope) {
        val previous = scanning
        scanning = viewModelScope.launch {
            previous?.cancel()
            withContext(NonCancellable) { previous?.join() }
            ensureActive()
            _state.value = DuplicatesState(scope, ScanPhase.Running(percent = null))
            val phase = try {
                withContext(Dispatchers.IO) { scanner.scan(scope.minBytes, ::onScanEvent) }.fold({ ScanPhase.Finished }, { ScanPhase.Failed })
            } catch (e: CancellationException) {
                _state.update { it.copy(phase = ScanPhase.Stopped) }
                throw e
            }
            _state.update { it.copy(phase = phase) }
        }
    }

    fun stopScan() {
        scanning?.cancel()
    }

    private fun onScanEvent(event: ScanEvent) = _state.update { state ->
        when (event) {
            is ScanEvent.Progress -> state.reaching((event.fraction * 100).toInt())
            is ScanEvent.Found -> state.adding(DuplicateGroup(event.copies.sortedWith(places.keepFirst)))
            ScanEvent.Unreadable -> state.copy(unreadable = state.unreadable + 1)
        }
    }

    fun toggle(copy: FileCopy) = _state.update { state -> state.changing { it.toggle(copy) } }

    fun markAllButSuggested() = _state.update { state -> state.changing { it.markAllButSuggested() } }

    fun unmarkAll() = _state.update { state -> state.changing { it.unmarked() } }

    fun refresh() {
        refreshing?.cancel()
        refreshing = viewModelScope.launch {
            val groups = _state.value.found.map { it.group }
            val present = withContext(Dispatchers.IO) { groups.associateWith { it.copiesStillOnDisk() } }
            _state.update { state -> state.changing { choice -> present[choice.group]?.let(choice::withPresent) ?: choice } }
        }
    }

    fun deleteMarked(operations: OperationViewModel, changedMessage: (Int) -> String) {
        if (deleting?.isActive == true) return
        deleting = viewModelScope.launch {
            val chosen = _state.value.shown.filter { it.doomed.isNotEmpty() }
            val safe = chosen.safeToDeleteWithNothingElseRunning(operations)
            operations.deleteOfferingShellUndo(safe.flatMap { it.doomed }.map { FileOperationSource.Local(it.file) })
            if (safe.size < chosen.size) operations.filesChanged(changedMessage(chosen.size - safe.size))
        }
    }

    private suspend fun List<GroupChoice>.safeToDeleteWithNothingElseRunning(operations: OperationViewModel): List<GroupChoice> {
        while (true) {
            val tick = operations.refreshTick.value
            val safe = withContext(Dispatchers.IO) { filter { it.isSafeToDelete() } }
            if (operations.busy.value || operations.refreshTick.value == tick) return safe
        }
    }
}
