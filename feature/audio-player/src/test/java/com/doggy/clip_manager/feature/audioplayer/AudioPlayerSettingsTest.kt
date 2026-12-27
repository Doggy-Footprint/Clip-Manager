package com.doggy.clip_manager.feature.audioplayer

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AudioPlayerSettingsTest {
    private fun settings() = AudioPlayerSettings(MemoryDataStore())

    @Test
    fun theFloatingPlayer_isOffAtFirst() = runTest {
        assertEquals(false, settings().floating.first())
    }

    @Test
    fun aBackup_bringsTheFloatingPlayerSettingToAnotherPhone() = runTest {
        val backup = settings().apply { setFloating(true) }.export()

        val restored = settings().apply { import(backup) }

        assertEquals(true, restored.floating.first())
    }

    @Test
    fun anUnreadableBackup_changesNothing() = runTest {
        val settings = settings().apply { setFloating(true) }

        listOf("", "{", "[]", """{"floating":"maybe"}""").forEach { settings.import(it) }

        assertEquals(true, settings.floating.first())
    }

    @Test
    fun aBackupFromANewerVersion_keepsWhatIsKnown() = runTest {
        val settings = settings()

        settings.import("""{"floating":true,"later":1}""")

        assertEquals(true, settings.floating.first())
    }
}
