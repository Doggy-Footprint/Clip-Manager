package com.doggy.clip_manager.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.settings.AppSettingsRepository
import com.doggy.clip_manager.core.model.ThemeMode
import com.doggy.clip_manager.core.model.ViewerBackground
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

@HiltViewModel
class AppSettingsViewModel @Inject constructor(private val settings: AppSettingsRepository) : ViewModel() {
    val themeMode: StateFlow<ThemeMode> = settings.themeMode.knownBeforeTheFirstFrame()
    val viewerBackground: StateFlow<ViewerBackground> = settings.viewerBackground.knownBeforeTheFirstFrame()

    fun storedLastTabId(): String? = runBlocking { settings.lastTabId.first() }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settings.setThemeMode(mode) }
    }

    fun setViewerBackground(background: ViewerBackground) {
        viewModelScope.launch { settings.setViewerBackground(background) }
    }

    fun setLastTabId(id: String) {
        viewModelScope.launch { settings.setLastTabId(id) }
    }

    private fun <T> Flow<T>.knownBeforeTheFirstFrame(): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.Eagerly, runBlocking { first() })
}
