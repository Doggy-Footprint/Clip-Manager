package com.doggy.clip_manager.feature.videoplayer

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlayerSettingsTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val look = SubtitleLook(SubtitleSize.LARGE, SubtitleColor.YELLOW, background = true, SubtitleHeight.HIGH)
    private val changed = PlayerSettings(repeat = RepeatMode.ALL, shuffle = true, aspect = AspectMode.FILL, subtitles = look)

    private fun <T> withRepository(use: suspend (PlayerSettingsRepository) -> T): T = runBlocking {
        val job = Job()
        val store: DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) {
            File(temp.root, "player.preferences_pb")
        }
        try {
            use(PlayerSettingsRepository(store))
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun nothingStored_playsTheListOnceInOrderAndFitsTheScreen() {
        assertEquals(PlayerSettings(RepeatMode.OFF, shuffle = false, AspectMode.FIT), withRepository { it.settings.first() })
    }

    @Test
    fun everySetting_isReadBackAfterTheAppRestarts() {
        withRepository { it.update { changed } }

        assertEquals(changed, withRepository { it.settings.first() })
    }

    @Test
    fun changingOneSetting_keepsTheOthers() {
        withRepository { it.update { changed } }

        withRepository { it.update { copy(shuffle = false) } }

        assertEquals(changed.copy(shuffle = false), withRepository { it.settings.first() })
    }

    @Test
    fun theAspectChosenInAnOlderVersion_isKept() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        context.getSharedPreferences(PLAYER_SETTINGS_NAME, Context.MODE_PRIVATE).edit { putString("aspect_mode", "RATIO_16_9") }

        val settings = PlayerSettingsRepository(playerSettingsStore(context)).settings.first()

        assertEquals(PlayerSettings(aspect = AspectMode.RATIO_16_9), settings)
    }

    @Test
    fun aStoredSubtitleLookThisVersionDoesNotKnow_fallsBackToTheDefault() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        context.getSharedPreferences(PLAYER_SETTINGS_NAME, Context.MODE_PRIVATE).edit {
            putString("subtitle_size", "GIGANTIC")
            putString("subtitle_color", "GREEN")
            putString("subtitle_height", "")
        }

        val settings = PlayerSettingsRepository(playerSettingsStore(context)).settings.first()

        assertEquals(SubtitleLook(color = SubtitleColor.GREEN), settings.subtitles)
    }

    @Test
    fun aBackup_bringsTheSettingsToAnotherDevice() = runBlocking {
        val old = PlayerSettingsRepository(InMemoryPreferences()).apply { update { changed } }
        val new = PlayerSettingsRepository(InMemoryPreferences())

        PlayerSettingsBackup(new).import(PlayerSettingsBackup(old).export())

        assertEquals(changed, new.settings.first())
    }

    @Test
    fun aBackupFromANewerVersion_fallsBackToTheDefaultForAValueItDoesNotKnow() = runBlocking {
        val repository = PlayerSettingsRepository(InMemoryPreferences()).apply { update { changed } }

        PlayerSettingsBackup(repository).import("""{"repeat":"BACKWARDS","shuffle":true,"aspect":"FILL","crossfade":3}""")

        assertEquals(PlayerSettings(RepeatMode.OFF, shuffle = true, AspectMode.FILL), repository.settings.first())
    }

    @Test
    fun aBackupWithAnUnknownSubtitleLook_keepsTheValuesItKnows() = runBlocking {
        val repository = PlayerSettingsRepository(InMemoryPreferences())

        PlayerSettingsBackup(repository).import("""{"subtitles":{"size":"GIGANTIC","color":"SKY","font":"Serif"}}""")

        assertEquals(SubtitleLook(color = SubtitleColor.SKY), repository.settings.first().subtitles)
    }
}
