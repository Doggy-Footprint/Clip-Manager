package com.doggy.clip_manager.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.doggy.clip_manager.core.model.ThemeMode
import com.doggy.clip_manager.core.model.ViewerBackground
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppSettingsRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun file() = File(tempFolder.root, "settings/app_settings.preferences_pb")

    private fun <T> withStore(file: File = file(), use: suspend (DataStore<Preferences>) -> T): T = runBlocking {
        val job = Job()
        val store = PreferenceDataStoreFactory.create(corruptionHandler = emptyWhenCorrupted, scope = CoroutineScope(Dispatchers.IO + job)) { file }
        try {
            use(store)
        } finally {
            job.cancelAndJoin()
        }
    }

    private fun <T> withSettings(file: File = file(), use: suspend (AppSettingsRepository) -> T): T =
        withStore(file) { use(DataStoreAppSettingsRepository(it)) }

    @Test
    fun nothingStored_followsTheSystemWithDarkCharcoalAndNoTabOrVoiceFolder() = withSettings { settings ->
        assertEquals(ThemeMode.SYSTEM, settings.themeMode.first())
        assertEquals(ViewerBackground.DARK_CHARCOAL, settings.viewerBackground.first())
        assertNull(settings.lastTabId.first())
        assertEquals(emptyList<String>(), settings.voiceFolders.first())
    }

    @Test
    fun storedValues_areReadBackAfterTheAppRestarts() {
        withSettings { settings ->
            settings.setThemeMode(ThemeMode.DARK)
            settings.setViewerBackground(ViewerBackground.WARM_SEPIA)
            settings.setLastTabId("audio")
        }

        withSettings { settings ->
            assertEquals(ThemeMode.DARK, settings.themeMode.first())
            assertEquals(ViewerBackground.WARM_SEPIA, settings.viewerBackground.first())
            assertEquals("audio", settings.lastTabId.first())
        }
    }

    @Test
    fun everyChoice_isStoredUnderItsOwnName() = withSettings { settings ->
        val themes = ThemeMode.entries.map { settings.setThemeMode(it); settings.themeMode.first() }
        val backgrounds = ViewerBackground.entries.map { settings.setViewerBackground(it); settings.viewerBackground.first() }

        assertEquals(ThemeMode.entries, themes)
        assertEquals(ViewerBackground.entries, backgrounds)
    }

    @Test
    fun voiceFolders_keepTheOrderTheyWereAddedInAfterTheAppRestarts() {
        withSettings { settings ->
            listOf("/sdcard/voice", "/sdcard/asmr\nold", "/storage/1234-ABCD/a, b").forEach { settings.addVoiceFolder(it) }
        }

        withSettings { settings ->
            assertEquals(listOf("/sdcard/voice", "/sdcard/asmr\nold", "/storage/1234-ABCD/a, b"), settings.voiceFolders.first())
        }
    }

    @Test
    fun voiceFolderAddedTwice_isKeptOnceInItsFirstPlaceWithoutTrailingSlashes() = withSettings { settings ->
        listOf("/sdcard/voice//", "/sdcard/asmr", "/sdcard/voice", "/").forEach { settings.addVoiceFolder(it) }

        assertEquals(listOf("/sdcard/voice", "/sdcard/asmr", "/"), settings.voiceFolders.first())
    }

    @Test
    fun removedVoiceFolder_leavesTheOthersInOrder() = withSettings { settings ->
        listOf("/a", "/b", "/c").forEach { settings.addVoiceFolder(it) }

        settings.removeVoiceFolder("/b/")
        settings.removeVoiceFolder("/missing")
        assertEquals(listOf("/a", "/c"), settings.voiceFolders.first())

        listOf("/a", "/c").forEach { settings.removeVoiceFolder(it) }
        assertEquals(emptyList<String>(), settings.voiceFolders.first())
    }

    @Test
    fun movedFolder_takesTheVoiceFoldersAtAndBelowItAlong() = withStore { store ->
        val settings = DataStoreAppSettingsRepository(store)
        listOf("/sdcard/voice", "/sdcard/voice/new", "/sdcard/voices", "/sdcard").forEach { settings.addVoiceFolder(it) }

        settings.onMoved("/sdcard/voice", "/storage/1234-ABCD/asmr")

        assertEquals(
            listOf("/storage/1234-ABCD/asmr", "/storage/1234-ABCD/asmr/new", "/sdcard/voices", "/sdcard"),
            settings.voiceFolders.first(),
        )
    }

    @Test
    fun voiceFolderMovedOntoAnother_isKeptOnce() = withStore { store ->
        val settings = DataStoreAppSettingsRepository(store)
        listOf("/a", "/b").forEach { settings.addVoiceFolder(it) }

        settings.onMoved("/a", "/b")

        assertEquals(listOf("/b"), settings.voiceFolders.first())
    }

    @Test
    fun relativeVoiceFolder_isRejectedAndStoresNothing() = withSettings { settings ->
        listOf("", "voice").forEach { path ->
            assertThrows(IllegalArgumentException::class.java) { runBlocking { settings.addVoiceFolder(path) } }
        }

        assertEquals(emptyList<String>(), settings.voiceFolders.first())
    }

    @Test
    fun unknownStoredValues_fallBackToTheDefaults() {
        withStore { store ->
            store.edit {
                it[stringPreferencesKey("theme_mode")] = "SOLARIZED"
                it[stringPreferencesKey("viewer_background")] = "PLAID"
            }
        }

        withSettings { settings ->
            assertEquals(ThemeMode.SYSTEM, settings.themeMode.first())
            assertEquals(ViewerBackground.DARK_CHARCOAL, settings.viewerBackground.first())
        }
    }

    @Test
    fun damagedFile_startsFromTheDefaultsAndCanBeWrittenAgain() {
        file().apply { parentFile?.mkdirs() }.writeBytes(ByteArray(64) { 0x7f })

        withSettings { settings ->
            assertEquals(ThemeMode.SYSTEM, settings.themeMode.first())
            settings.setThemeMode(ThemeMode.LIGHT)
            assertEquals(ThemeMode.LIGHT, settings.themeMode.first())
        }
    }

    @Test
    fun settingThatCannotBeWritten_keepsTheOldValueWithoutFailing() {
        val notAFolder = tempFolder.newFile("occupied")

        withSettings(File(notAFolder, "app_settings.preferences_pb")) { settings ->
            settings.setThemeMode(ThemeMode.DARK)

            assertEquals(ThemeMode.SYSTEM, settings.themeMode.first())
        }
    }
}
