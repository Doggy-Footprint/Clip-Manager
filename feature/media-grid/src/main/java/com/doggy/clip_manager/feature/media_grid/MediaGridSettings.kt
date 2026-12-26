package com.doggy.clip_manager.feature.media_grid

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.doggy.clip_manager.core.extension.BackupPart
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.folderPath
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import javax.inject.Inject

private const val TAG = "MediaGridSettings"
private val STORED = stringPreferencesKey("settings")

internal val gridJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}

@Serializable
internal data class CardParts(val thumbnail: Boolean = true, val name: Boolean = true, val size: Boolean = true)

@Serializable
internal enum class CardLayout {
    GRID,
    LIST,
    ;

    companion object {
        fun startingFor(kind: MediaKind): CardLayout = if (kind == MediaKind.AUDIO) LIST else GRID
    }
}

@Serializable
internal data class MediaGridSettings(
    val sorts: Map<MediaKind, SortOrder> = emptyMap(),
    val layouts: Map<MediaKind, CardLayout> = emptyMap(),
    val folders: Map<MediaKind, Set<String>> = emptyMap(),
    val card: CardParts = CardParts(),
    val lastOpened: Map<MediaKind, String> = emptyMap(),
    val resumeHiddenAtMs: Map<MediaKind, Long> = emptyMap(),
) {
    fun sortOf(kind: MediaKind): SortOrder = sorts[kind] ?: SortOrder.startingFor(kind)

    fun layoutOf(kind: MediaKind): CardLayout = layouts[kind] ?: CardLayout.startingFor(kind)

    fun foldersOf(kind: MediaKind): Set<String> = folders[kind].orEmpty()

    fun choosingSort(kind: MediaKind, key: GridSort) = copy(sorts = sorts + (kind to sortOf(kind).choosing(key)))

    fun followingMove(from: String, to: String): MediaGridSettings = copy(
        folders = folders.mapValues { (_, paths) -> paths.mapTo(LinkedHashSet()) { it.moved(from, to) } },
        lastOpened = lastOpened.mapValues { (_, path) -> path.moved(from, to) },
    )

    fun takingIn(backup: MediaGridSettings): MediaGridSettings = copy(
        sorts = sorts + backup.sorts,
        layouts = layouts + backup.layouts,
        folders = (folders.keys + backup.folders.keys).associateWith { kind ->
            foldersOf(kind) + backup.foldersOf(kind).filter { it.startsWith('/') }.map(::folderPath)
        },
        card = backup.card,
    )
}

private fun String.moved(from: String, to: String): String = if (this == from || isBelow(from)) to + removePrefix(from) else this

internal class MediaGridSettingsStore(private val store: DataStore<Preferences>) {
    val settings: Flow<MediaGridSettings> = store.data
        .catch { failure -> if (failure is IOException) emit(emptyPreferences()) else throw failure }
        .map { stored(it[STORED]) }
        .distinctUntilChanged()

    suspend fun update(change: (MediaGridSettings) -> MediaGridSettings) {
        try {
            store.edit { it[STORED] = gridJson.encodeToString(change(stored(it[STORED]))) }
        } catch (e: IOException) {
            Log.w(TAG, "the settings were not saved", e)
        }
    }

    private fun stored(json: String?): MediaGridSettings = try {
        if (json == null) MediaGridSettings() else gridJson.decodeFromString(json)
    } catch (e: SerializationException) {
        Log.w(TAG, "the stored settings are unreadable", e)
        MediaGridSettings()
    }
}

internal class MediaGridBackup @Inject constructor(private val store: MediaGridSettingsStore) : BackupPart {
    override val id = "media-grid"

    override suspend fun export(): String = gridJson.encodeToString(store.settings.first().copy(lastOpened = emptyMap(), resumeHiddenAtMs = emptyMap()))

    override suspend fun import(content: String) {
        val backup = gridJson.decodeFromString<MediaGridSettings>(content)
        store.update { it.takingIn(backup) }
    }
}
