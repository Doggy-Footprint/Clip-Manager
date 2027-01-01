package com.doggy.clip_manager.core.operation

import com.doggy.clip_manager.core.model.FileOperationSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class SelectionState {
    private val _mode = MutableStateFlow(false)
    val mode: StateFlow<Boolean> = _mode.asStateFlow()

    private val _sources = MutableStateFlow(Selection())
    val sources: StateFlow<List<FileOperationSource>> = _sources.asStateFlow()

    fun enter() {
        _mode.value = true
    }

    fun beginWith(source: FileOperationSource) {
        enter()
        _sources.value += source
    }

    fun replaceWith(sources: List<FileOperationSource>) {
        enter()
        _sources.value = Selection(sources)
    }

    fun clear() {
        _mode.value = false
        _sources.value = Selection()
    }

    fun toggle(source: FileOperationSource) {
        val selection = _sources.value
        _sources.value = if (source in selection) selection - source else selection + source
    }

    fun drop(sources: List<FileOperationSource>) {
        _sources.value = _sources.value.without(sources)
        if (_sources.value.isEmpty()) _mode.value = false
    }
}
