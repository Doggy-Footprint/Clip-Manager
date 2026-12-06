package com.doggy.clip_manager.feature.media_grid

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.SavedStateHandle
import com.doggy.clip_manager.core.data.media.MediaRepository
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MediaQuery
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class MediaGridRouteTabSwitchTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private fun entry(name: String, kind: MediaKind) = MediaEntry(
        uri = "content://media/external/$name",
        filePath = null,
        displayName = name,
        kind = kind,
        bucketName = null,
        dateModifiedSeconds = 0,
        durationMs = null,
    )

    private val clip = entry("clip.mp4", MediaKind.VIDEO)
    private val song = entry("song.mp3", MediaKind.AUDIO)

    @Test
    fun switchingTabs_showsTheNewTabsListWithoutTheOldTabsInBetween() {
        Shadows.shadowOf(composeTestRule.activity.application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val audioScanned = CompletableDeferred<Unit>()
        val media = object : MediaRepository {
            override suspend fun query(query: MediaQuery): List<MediaEntry> {
                if (MediaKind.AUDIO in query.kinds) audioScanned.await()
                return listOf(clip, song).filter { it.kind in query.kinds }
            }
        }
        val context = composeTestRule.activity
        val archives = ArchiveRepository()
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        val viewModel = MediaGridViewModel(media, SavedStateHandle())
        var tab by mutableStateOf(MediaKind.VIDEO)
        composeTestRule.setContent {
            key(tab) {
                MediaGridRoute(kind = tab, navigator = RecordingNavigator(), viewModel = viewModel, operations = operations)
            }
        }
        composeTestRule.waitUntilAtLeastOneExists(hasText(clip.displayName), 5_000)

        tab = MediaKind.AUDIO
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(clip.displayName).assertDoesNotExist()

        audioScanned.complete(Unit)
        composeTestRule.waitUntilAtLeastOneExists(hasText(song.displayName), 5_000)
        composeTestRule.onNodeWithText(clip.displayName).assertDoesNotExist()
    }
}
