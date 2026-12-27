package com.doggy.clip_manager.feature.audioplayer

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.doggy.clip_manager.core.extension.BackupPart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException

private const val TAG = "AudioPlayerSettings"
private val FLOATING = booleanPreferencesKey("floating")
private val lenientJson = Json { ignoreUnknownKeys = true }

@Serializable
private data class SavedSettings(val floating: Boolean = false)

internal class AudioPlayerSettings(private val store: DataStore<Preferences>) : BackupPart {
    override val id = "audio-player"

    val floating: Flow<Boolean> = store.data
        .catch { failure -> if (failure is IOException) emit(emptyPreferences()) else throw failure }
        .map { it[FLOATING] ?: false }
        .distinctUntilChanged()

    suspend fun setFloating(floating: Boolean) {
        try {
            store.edit { it[FLOATING] = floating }
        } catch (e: IOException) {
            Log.w(TAG, "${FLOATING.name} was not saved", e)
        }
    }

    override suspend fun export(): String = lenientJson.encodeToString(SavedSettings.serializer(), SavedSettings(floating.first()))

    override suspend fun import(content: String) {
        val saved = try {
            lenientJson.decodeFromString(SavedSettings.serializer(), content)
        } catch (e: SerializationException) {
            Log.w(TAG, "the backup has no readable audio player settings", e)
            return
        }
        setFloating(saved.floating)
    }
}
