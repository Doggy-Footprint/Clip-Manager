package com.doggy.clip_manager.feature.media_grid

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.SavedStateHandle
import com.doggy.clip_manager.core.data.media.MediaRepository
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MediaQuery
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class MediaGridRouteBackTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val clip = MediaEntry(
        uri = "content://media/external/video/1",
        filePath = null,
        displayName = "clip-a",
        kind = MediaKind.VIDEO,
        bucketName = null,
        dateModifiedSeconds = 0,
        durationMs = null,
    )

    @Test
    fun back_whileSelecting_endsTheSelectionInsteadOfLeavingTheApp() {
        Shadows.shadowOf(composeTestRule.activity.application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val media = object : MediaRepository {
            override suspend fun query(query: MediaQuery): List<MediaEntry> = listOf(clip)
        }
        val context = composeTestRule.activity
        val archives = ArchiveRepository()
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            MediaGridRoute(
                kind = MediaKind.VIDEO,
                navigator = RecordingNavigator(),
                viewModel = MediaGridViewModel(media, SavedStateHandle()),
                operations = operations,
            )
        }
        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodesWithText(clip.displayName).fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNodeWithText(clip.displayName).performTouchInput { longClick() }
        composeTestRule.waitRunningMain(5_000) { operations.selectionMode.value }

        composeTestRule.runOnUiThread { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()

        assertFalse(operations.selectionMode.value)
        assertFalse(composeTestRule.activity.isFinishing)
    }
}
