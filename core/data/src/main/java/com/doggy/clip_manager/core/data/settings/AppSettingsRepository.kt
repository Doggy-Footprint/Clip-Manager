package com.doggy.clip_manager.core.data.settings

import com.doggy.clip_manager.core.model.ThemeMode
import com.doggy.clip_manager.core.model.ViewerBackground
import kotlinx.coroutines.flow.Flow

interface AppSettingsRepository {
    val themeMode: Flow<ThemeMode>
    val viewerBackground: Flow<ViewerBackground>
    val lastTabId: Flow<String?>
    val voiceFolders: Flow<List<String>>

    suspend fun setThemeMode(mode: ThemeMode)

    suspend fun setViewerBackground(background: ViewerBackground)

    suspend fun setLastTabId(id: String)

    suspend fun addVoiceFolder(path: String)

    suspend fun removeVoiceFolder(path: String)
}
