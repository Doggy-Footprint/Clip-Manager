package com.doggy.clip_manager.core.testing.repository

import com.doggy.clip_manager.core.data.settings.AppSettingsRepository
import com.doggy.clip_manager.core.model.ThemeMode
import com.doggy.clip_manager.core.model.ViewerBackground
import com.doggy.clip_manager.core.model.folderPath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class TestAppSettingsRepository : AppSettingsRepository {
    override val themeMode = MutableStateFlow(ThemeMode.SYSTEM)
    override val viewerBackground = MutableStateFlow(ViewerBackground.DARK_CHARCOAL)
    override val lastTabId = MutableStateFlow<String?>(null)
    override val voiceFolders = MutableStateFlow<List<String>>(emptyList())

    override suspend fun setThemeMode(mode: ThemeMode) {
        themeMode.value = mode
    }

    override suspend fun setViewerBackground(background: ViewerBackground) {
        viewerBackground.value = background
    }

    override suspend fun setLastTabId(id: String) {
        lastTabId.value = id
    }

    override suspend fun addVoiceFolder(path: String) = voiceFolders.update { (it + folderPath(path)).distinct() }

    override suspend fun removeVoiceFolder(path: String) = voiceFolders.update { it - folderPath(path) }
}
