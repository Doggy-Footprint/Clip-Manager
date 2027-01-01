package com.doggy.clip_manager.core.operation

import com.doggy.clip_manager.core.model.FileOperationSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class Conflicts {
    private val _onScreen = MutableStateFlow<FileOperationSource?>(null)
    val onScreen: StateFlow<FileOperationSource?> = _onScreen.asStateFlow()

    private val _inShell = MutableStateFlow<FileOperationSource?>(null)
    val inShell: StateFlow<FileOperationSource?> = _inShell.asStateFlow()

    fun ask(source: FileOperationSource, inShell: Boolean) {
        (if (inShell) _inShell else _onScreen).value = source
    }

    fun clear() {
        _onScreen.value = null
        _inShell.value = null
    }
}
