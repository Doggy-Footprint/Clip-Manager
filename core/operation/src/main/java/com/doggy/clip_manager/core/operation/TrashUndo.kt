package com.doggy.clip_manager.core.operation

import com.doggy.clip_manager.core.data.operation.TrashEntry
import com.doggy.clip_manager.core.data.operation.TrashOutcome
import com.doggy.clip_manager.core.model.FileOperationSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal const val UNDO_WINDOW_MS = 10_000L

internal class TrashUndo(private val scope: CoroutineScope) {
    private val _onScreen = MutableStateFlow<List<TrashEntry>>(emptyList())
    val onScreen: StateFlow<List<TrashEntry>> = _onScreen.asStateFlow()

    private val _inShell = MutableStateFlow<List<TrashEntry>>(emptyList())
    val inShell: StateFlow<List<TrashEntry>> = _inShell.asStateFlow()

    private val _trashed = MutableSharedFlow<FileOperationSource>(extraBufferCapacity = Int.MAX_VALUE)
    val trashed: SharedFlow<FileOperationSource> = _trashed.asSharedFlow()

    private var expiry: Job? = null

    fun record(outcome: TrashOutcome.Trashed, restorable: List<TrashEntry>?): List<TrashEntry>? {
        _trashed.tryEmit(outcome.source)
        return if (outcome.source is FileOperationSource.Archived) restorable else restorable?.plus(outcome.entry)
    }

    fun offer(entries: List<TrashEntry>, inShell: Boolean) {
        if (inShell) {
            _inShell.value = entries
            return
        }
        expiry?.cancel()
        expiry = scope.launch {
            delay(UNDO_WINDOW_MS)
            _onScreen.value = emptyList()
        }
        _onScreen.value = entries
    }

    fun dropFromScreen() {
        expiry?.cancel()
        _onScreen.value = emptyList()
    }

    fun takeFromShell() {
        _inShell.value = emptyList()
    }
}
