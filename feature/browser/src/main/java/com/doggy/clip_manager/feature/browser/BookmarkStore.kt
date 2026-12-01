package com.doggy.clip_manager.feature.browser

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject

data class Bookmark(val dir: File, val missing: Boolean)

interface BookmarkStore {
    fun load(): List<File>
    fun save(folders: List<File>)
}

internal class SharedPreferencesBookmarkStore @Inject constructor(
    @ApplicationContext context: Context,
) : BookmarkStore {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun load(): List<File> {
        val stored = prefs.getString(KEY_FOLDERS, null) ?: return emptyList()
        return try {
            Json.decodeFromString<List<String>>(stored).map(::File)
        } catch (_: SerializationException) {
            emptyList()
        }
    }

    override fun save(folders: List<File>) {
        prefs.edit().putString(KEY_FOLDERS, Json.encodeToString(folders.map { it.path })).apply()
    }

    private companion object {
        const val PREFS_NAME = "feature_browser_bookmarks"
        const val KEY_FOLDERS = "folders"
    }
}
