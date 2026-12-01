package com.doggy.clip_manager.feature.editor

import androidx.lifecycle.SavedStateHandle

internal fun copySavedStateHandle(original: SavedStateHandle): SavedStateHandle {
    val copiedValues = original.keys().associateWith { key -> original.get<Any?>(key) }
    return SavedStateHandle(copiedValues)
}
