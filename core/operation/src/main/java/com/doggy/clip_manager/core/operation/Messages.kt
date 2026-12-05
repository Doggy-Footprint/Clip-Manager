package com.doggy.clip_manager.core.operation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class Messages {
    private val _onScreen = MutableStateFlow<String?>(null)
    val onScreen: StateFlow<String?> = _onScreen.asStateFlow()

    private val _inShell = MutableStateFlow<String?>(null)
    val inShell: StateFlow<String?> = _inShell.asStateFlow()

    fun say(text: String, inShell: Boolean = false) {
        (if (inShell) _inShell else _onScreen).value = text
    }

    fun consume(inShell: Boolean = false) {
        (if (inShell) _inShell else _onScreen).value = null
    }
}
