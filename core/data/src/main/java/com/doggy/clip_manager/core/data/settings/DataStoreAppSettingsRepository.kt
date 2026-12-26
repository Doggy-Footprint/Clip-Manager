package com.doggy.clip_manager.core.data.settings

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.doggy.clip_manager.core.data.operation.FileMoveObserver
import com.doggy.clip_manager.core.model.ThemeMode
import com.doggy.clip_manager.core.model.ViewerBackground
import com.doggy.clip_manager.core.model.folderPath
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private const val TAG = "AppSettings"
private val THEME_MODE = stringPreferencesKey("theme_mode")
private val VIEWER_BACKGROUND = stringPreferencesKey("viewer_background")
private val LAST_TAB_ID = stringPreferencesKey("last_tab_id")
private val VOICE_FOLDERS = stringPreferencesKey("voice_folders")
private const val NEVER_IN_A_PATH = '\u0000'

internal val emptyWhenCorrupted = ReplaceFileCorruptionHandler { emptyPreferences() }

internal class DataStoreAppSettingsRepository(private val store: DataStore<Preferences>) : AppSettingsRepository, FileMoveObserver {
    override val themeMode: Flow<ThemeMode> = stored(THEME_MODE) { named(it, ThemeMode.SYSTEM) }
    override val viewerBackground: Flow<ViewerBackground> = stored(VIEWER_BACKGROUND) { named(it, ViewerBackground.DARK_CHARCOAL) }
    override val lastTabId: Flow<String?> = stored(LAST_TAB_ID) { it }
    override val voiceFolders: Flow<List<String>> = stored(VOICE_FOLDERS, ::folders)

    override suspend fun setThemeMode(mode: ThemeMode) = save(THEME_MODE) { mode.name }

    override suspend fun setViewerBackground(background: ViewerBackground) = save(VIEWER_BACKGROUND) { background.name }

    override suspend fun setLastTabId(id: String) = save(LAST_TAB_ID) { id }

    override suspend fun addVoiceFolder(path: String) = saveVoiceFolders { (it + folderPath(path)).distinct() }

    override suspend fun removeVoiceFolder(path: String) = saveVoiceFolders { it - folderPath(path) }

    override suspend fun onMoved(from: String, to: String) = saveVoiceFolders { folders ->
        folders.map { if (it == from || it.startsWith("$from/")) to + it.removePrefix(from) else it }.distinct()
    }

    private suspend fun saveVoiceFolders(change: (List<String>) -> List<String>) =
        save(VOICE_FOLDERS) { change(folders(it)).joinToString("$NEVER_IN_A_PATH") }

    private fun <T> stored(key: Preferences.Key<String>, parse: (String?) -> T): Flow<T> = store.data
        .catch { failure -> if (failure is IOException) emit(emptyPreferences()) else throw failure }
        .map { parse(it[key]) }
        .distinctUntilChanged()

    private suspend fun save(key: Preferences.Key<String>, change: (String?) -> String) {
        try {
            store.edit { it[key] = change(it[key]) }
        } catch (e: IOException) {
            Log.w(TAG, "${key.name} was not saved", e)
        }
    }
}

private fun folders(stored: String?): List<String> = stored.orEmpty().split(NEVER_IN_A_PATH).filter { it.isNotEmpty() }

private inline fun <reified E : Enum<E>> named(name: String?, default: E): E = enumValues<E>().firstOrNull { it.name == name } ?: default
