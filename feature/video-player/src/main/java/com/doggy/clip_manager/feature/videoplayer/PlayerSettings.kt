package com.doggy.clip_manager.feature.videoplayer

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.doggy.clip_manager.core.extension.BackupPart
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

internal const val PLAYER_SETTINGS_NAME = "feature_video_player"
private const val TAG = "PlayerSettings"
private val REPEAT_MODE = stringPreferencesKey("repeat_mode")
private val SHUFFLE = booleanPreferencesKey("shuffle")
private val ASPECT_MODE = stringPreferencesKey("aspect_mode")
private val SUBTITLE_SIZE = stringPreferencesKey("subtitle_size")
private val SUBTITLE_COLOR = stringPreferencesKey("subtitle_color")
private val SUBTITLE_BACKGROUND = booleanPreferencesKey("subtitle_background")
private val SUBTITLE_HEIGHT = stringPreferencesKey("subtitle_height")

@Serializable
internal data class PlayerSettings(
    val repeat: RepeatMode = RepeatMode.OFF,
    val shuffle: Boolean = false,
    val aspect: AspectMode = AspectMode.FIT,
    val subtitles: SubtitleLook = SubtitleLook(),
)

internal fun playerSettingsStore(context: Context): DataStore<Preferences> = PreferenceDataStoreFactory.create(
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
    migrations = listOf(SharedPreferencesMigration(context, PLAYER_SETTINGS_NAME)),
) { context.preferencesDataStoreFile(PLAYER_SETTINGS_NAME) }

internal class PlayerSettingsRepository(private val store: DataStore<Preferences>) {
    val settings: Flow<PlayerSettings> = store.data
        .catch { failure -> if (failure is IOException) emit(emptyPreferences()) else throw failure }
        .map { it.asPlayerSettings() }
        .distinctUntilChanged()

    suspend fun update(change: PlayerSettings.() -> PlayerSettings) {
        try {
            store.edit { stored ->
                val changed = stored.asPlayerSettings().change()
                stored[REPEAT_MODE] = changed.repeat.name
                stored[SHUFFLE] = changed.shuffle
                stored[ASPECT_MODE] = changed.aspect.name
                stored[SUBTITLE_SIZE] = changed.subtitles.size.name
                stored[SUBTITLE_COLOR] = changed.subtitles.color.name
                stored[SUBTITLE_BACKGROUND] = changed.subtitles.background
                stored[SUBTITLE_HEIGHT] = changed.subtitles.height.name
            }
        } catch (e: IOException) {
            Log.w(TAG, "player settings were not saved", e)
        }
    }

    private fun Preferences.asPlayerSettings(): PlayerSettings {
        val defaults = PlayerSettings()
        return PlayerSettings(
            repeat = named(this[REPEAT_MODE], defaults.repeat),
            shuffle = this[SHUFFLE] ?: defaults.shuffle,
            aspect = named(this[ASPECT_MODE], defaults.aspect),
            subtitles = SubtitleLook(
                size = named(this[SUBTITLE_SIZE], defaults.subtitles.size),
                color = named(this[SUBTITLE_COLOR], defaults.subtitles.color),
                background = this[SUBTITLE_BACKGROUND] ?: defaults.subtitles.background,
                height = named(this[SUBTITLE_HEIGHT], defaults.subtitles.height),
            ),
        )
    }
}

private inline fun <reified E : Enum<E>> named(name: String?, default: E): E = enumValues<E>().firstOrNull { it.name == name } ?: default

internal class PlayerSettingsBackup @Inject constructor(private val repository: PlayerSettingsRepository) : BackupPart {
    override val id = "video-player"

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    override suspend fun export(): String = json.encodeToString(PlayerSettings.serializer(), repository.settings.first())

    override suspend fun import(content: String) {
        val imported = json.decodeFromString(PlayerSettings.serializer(), content)
        repository.update { imported }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal object PlayerSettingsModule {
    @Provides
    @Singleton
    fun repository(@ApplicationContext context: Context): PlayerSettingsRepository = PlayerSettingsRepository(playerSettingsStore(context))
}

@Module
@InstallIn(SingletonComponent::class)
internal interface PlayerBackupModule {
    @Binds
    @IntoSet
    fun settings(backup: PlayerSettingsBackup): BackupPart
}
