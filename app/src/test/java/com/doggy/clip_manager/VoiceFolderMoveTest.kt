package com.doggy.clip_manager

import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.settings.AppSettingsRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [35])
class VoiceFolderMoveTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val storage = TemporaryFolder()

    @Inject
    lateinit var settings: AppSettingsRepository

    @Inject
    lateinit var operations: FileOperationRepository

    @Before
    fun setUp() = hiltRule.inject()

    @Test
    fun renamedVoiceFolder_isStillAVoiceFolder() = runBlocking {
        val folder = storage.newFolder("voice")
        settings.addVoiceFolder(folder.path)

        operations.rename(folder, "asmr")

        assertEquals(listOf(File(storage.root, "asmr").path), settings.voiceFolders.first())
    }
}
