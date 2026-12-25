package com.doggy.clip_manager.core.testing.repository

import com.doggy.clip_manager.core.data.settings.AppSettingsRepository
import com.doggy.clip_manager.core.model.ThemeMode
import com.doggy.clip_manager.core.model.ViewerBackground
import kotlinx.coroutines.flow.MutableStateFlow

class TestAppSettingsRepository : AppSettingsRepository {
    override val themeMode = MutableStateFlow(ThemeMode.SYSTEM)
    override val viewerBackground = MutableStateFlow(ViewerBackground.DARK_CHARCOAL)
    override val lastTabId = MutableStateFlow<String?>(null)

    override suspend fun setThemeMode(mode: ThemeMode) {
        themeMode.value = mode
    }

    override suspend fun setViewerBackground(background: ViewerBackground) {
        viewerBackground.value = background
    }

    override suspend fun setLastTabId(id: String) {
        lastTabId.value = id
    }
}
