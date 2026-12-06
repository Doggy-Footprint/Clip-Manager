package com.doggy.clip_manager.feature.media_grid

import androidx.lifecycle.SavedStateHandle
import android.Manifest
import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.media.MediaRepository
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MediaQuery
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class MediaGridRouteDeleteTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        TestPlainMediaContentProvider.reset()
    }

    private fun awaitUntil(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            check(System.currentTimeMillis() <= deadline) { "condition not met within ${timeoutMs}ms" }
            Thread.sleep(5)
        }
    }

    @Test
    fun deleteSelected_removesTheCellsWithoutAManualReloadAndEndsTheSelection() {
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        Robolectric.buildContentProvider(TestPlainMediaContentProvider::class.java)
            .create(TestPlainMediaContentProvider.AUTHORITY)
        val uriA = TestPlainMediaContentProvider.register("route-del-a", "a".toByteArray())
        val uriB = TestPlainMediaContentProvider.register("route-del-b", "b".toByteArray())
        val entryA = MediaEntry(
            uri = uriA.toString(), filePath = null, displayName = "route-del-a-video",
            kind = MediaKind.VIDEO, bucketName = null, dateModifiedSeconds = 0, durationMs = null,
        )
        val entryB = MediaEntry(
            uri = uriB.toString(), filePath = null, displayName = "route-del-b-video",
            kind = MediaKind.VIDEO, bucketName = null, dateModifiedSeconds = 0, durationMs = null,
        )
        val mediaRepository = object : MediaRepository {
            override suspend fun query(query: MediaQuery): List<MediaEntry> =
                listOf(entryA, entryB).filter {
                    it.kind in query.kinds && TestPlainMediaContentProvider.stillPresent(it.uri.substringAfterLast('/'))
                }
        }
        val mediaGridViewModel = MediaGridViewModel(mediaRepository, SavedStateHandle())
        val archives = ArchiveRepository()
        val trash = TrashRepository(context, archives) { System.currentTimeMillis() }
        val operations = OperationViewModel(FileOperationRepository(context, archives), trash)

        composeTestRule.setContent {
            MediaGridRoute(
                kind = MediaKind.VIDEO,
                navigator = RecordingNavigator(),
                viewModel = mediaGridViewModel,
                operations = operations,
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("선택").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(entryA.displayName).performClick()
        composeTestRule.onNodeWithText(entryB.displayName).performClick()
        composeTestRule.waitForIdle()
        assertEquals(2, operations.selected.value.size)

        composeTestRule.onNodeWithText("삭제").performClick()
        composeTestRule.waitForIdle()

        awaitUntil {
            !operations.busy.value &&
                !TestPlainMediaContentProvider.stillPresent("route-del-a") &&
                !TestPlainMediaContentProvider.stillPresent("route-del-b")
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(entryA.displayName).assertDoesNotExist()
        composeTestRule.onNodeWithText(entryB.displayName).assertDoesNotExist()
        assertTrue("selection must be cleared after delete completes", !operations.selectionMode.value)
        assertEquals(0, operations.selected.value.size)
        composeTestRule.onNodeWithText("선택").assertIsEnabled()
    }
}
