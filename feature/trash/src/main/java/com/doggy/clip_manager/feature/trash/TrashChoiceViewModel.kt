package com.doggy.clip_manager.feature.trash

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class TrashChoiceViewModel : ViewModel() {
    private val _ids = MutableStateFlow<Set<String>>(emptySet())
    val ids: StateFlow<Set<String>> = _ids.asStateFlow()

    fun choose(ids: Set<String>) {
        _ids.value = ids
    }

    fun clear() = choose(emptySet())
}
