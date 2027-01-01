package com.doggy.clip_manager.core.operation

import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal class PropertiesProbe(private val repository: FileOperationRepository, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow<PropertiesState?>(null)
    val state: StateFlow<PropertiesState?> = _state.asStateFlow()

    private var measuring: Job? = null

    fun start(sources: List<FileOperationSource>) {
        if (sources.isEmpty()) return
        measuring?.cancel()
        _state.value = PropertiesState.Measuring(sources)
        measuring = scope.launch {
            _state.value = PropertiesState.Measured(sources, sources.map { repository.inspect(it) })
        }
    }

    fun stop() {
        measuring?.cancel()
        _state.value = null
    }
}
