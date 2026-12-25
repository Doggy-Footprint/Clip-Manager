package com.doggy.clip_manager.core.data.settings

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.doggy.clip_manager.core.model.ThemeMode
import com.doggy.clip_manager.core.model.ViewerBackground
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private const val TAG = "AppSettings"
private val THEME_MODE = stringPreferencesKey("theme_mode")
private val VIEWER_BACKGROUND = stringPreferencesKey("viewer_background")
private val LAST_TAB_ID = stringPreferencesKey("last_tab_id")

internal val emptyWhenCorrupted = ReplaceFileCorruptionHandler { emptyPreferences() }

internal class DataStoreAppSettingsRepository(private val store: DataStore<Preferences>) : AppSettingsRepository {
    override val themeMode: Flow<ThemeMode> = stored(THEME_MODE) { named(it, ThemeMode.SYSTEM) }
    override val viewerBackground: Flow<ViewerBackground> = stored(VIEWER_BACKGROUND) { named(it, ViewerBackground.DARK_CHARCOAL) }
    override val lastTabId: Flow<String?> = stored(LAST_TAB_ID) { it }

    override suspend fun setThemeMode(mode: ThemeMode) = save(THEME_MODE, mode.name)

    override suspend fun setViewerBackground(background: ViewerBackground) = save(VIEWER_BACKGROUND, background.name)

    override suspend fun setLastTabId(id: String) = save(LAST_TAB_ID, id)

    private fun <T> stored(key: Preferences.Key<String>, parse: (String?) -> T): Flow<T> = store.data
        .catch { failure -> if (failure is IOException) emit(emptyPreferences()) else throw failure }
        .map { parse(it[key]) }
        .distinctUntilChanged()

    private suspend fun save(key: Preferences.Key<String>, value: String) {
        try {
            store.edit { it[key] = value }
        } catch (e: IOException) {
            Log.w(TAG, "${key.name} was not saved", e)
        }
    }
}

private inline fun <reified E : Enum<E>> named(name: String?, default: E): E = enumValues<E>().firstOrNull { it.name == name } ?: default
