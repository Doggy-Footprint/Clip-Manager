package com.doggy.clip_manager.core.operation

import com.doggy.clip_manager.core.data.operation.TransferProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class Work {
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _progress = MutableStateFlow<TransferProgress?>(null)
    val progress: StateFlow<TransferProgress?> = _progress.asStateFlow()

    private val _kind = MutableStateFlow(TransferKind.COPY)
    val kind: StateFlow<TransferKind> = _kind.asStateFlow()

    val running: Boolean get() = _busy.value

    fun begin(kind: TransferKind, progress: TransferProgress = TransferProgress()) {
        _kind.value = kind
        resume(progress)
    }

    fun resume(progress: TransferProgress) {
        _busy.value = true
        _progress.value = progress
    }

    fun report(progress: TransferProgress) {
        _progress.value = progress
    }

    fun hold() {
        _busy.value = true
    }

    fun end() {
        _progress.value = null
        _busy.value = false
    }
}
