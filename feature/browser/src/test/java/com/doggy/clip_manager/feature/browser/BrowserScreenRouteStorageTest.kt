package com.doggy.clip_manager.feature.browser

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

private const val GB = 1_000_000_000L

private class SizedFolder(path: String, private val total: Long, var free: Long) : File(path) {
    override fun getTotalSpace() = total

    override fun getUsableSpace() = free
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class BrowserScreenRouteStorageTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val volumes = MutableStateFlow(emptyList<StorageVolume>())
    private lateinit var internal: SizedFolder
    private lateinit var card: StorageVolume
    private lateinit var operations: OperationViewModel

    @Before
    fun createVolumes() {
        internal = SizedFolder(tempFolder.newFolder("0").path, total = 64 * GB, free = 20 * GB)
        card = StorageVolume("SD 카드", SizedFolder(tempFolder.newFolder("1A2B-3C4D").path, total = 32 * GB, free = 31 * GB))
    }

    private fun showRoute(compact: Boolean = false) {
        Shadows.shadowOf(composeTestRule.activity.application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val context = composeTestRule.activity
        val archives = ArchiveRepository()
        val viewModel = BrowserViewModel(TestDirFileRepository(internal, volumes), archives, InMemoryListingOptionsStore(), TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles)
        operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            BrowserScreenRoute(compact = compact, navigator = RecordingNavigator(), viewModel = viewModel, operations = operations)
        }
        composeTestRule.waitForIdle()
    }

    private fun shows(text: String): Boolean = composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun awaitText(text: String) = composeTestRule.waitRunningMain(5_000) { shows(text) }

    private fun spacesShown(): Int = composeTestRule.onAllNodesWithText("사용 ·", substring = true).fetchSemanticsNodes().size

    @Test
    fun root_showsTheUsedAndFreeSpaceOfEveryVolume() {
        File(internal, "Movies").mkdir()
        volumes.value = listOf(card)
        showRoute()

        awaitText("내장 저장소 · 44 GB 사용 · 20 GB 남음")
        awaitText("SD 카드 · 1.0 GB 사용 · 31 GB 남음")
        composeTestRule.onNodeWithText("Movies").assertIsDisplayed()
    }

    @Test
    fun root_withoutAnyFileStillShowsTheSpace() {
        showRoute()

        awaitText("내장 저장소 · 44 GB 사용 · 20 GB 남음")
        composeTestRule.onNodeWithText("빈 폴더입니다").assertIsDisplayed()
    }

    @Test
    fun space_followsTheFilesAndTheVolumes() {
        showRoute()
        awaitText("내장 저장소 · 44 GB 사용 · 20 GB 남음")

        internal.free = 10 * GB
        composeTestRule.runOnUiThread { operations.filesChanged() }
        awaitText("내장 저장소 · 54 GB 사용 · 10 GB 남음")

        volumes.value = listOf(card)
        composeTestRule.waitRunningMain(5_000) { spacesShown() == 2 }
        volumes.value = emptyList()
        composeTestRule.waitRunningMain(5_000) { spacesShown() == 1 }
    }

    @Test
    fun space_isShownAtAStorageRootOnly() {
        File(internal, "Movies").mkdir()
        showRoute()
        awaitText("내장 저장소 · 44 GB 사용 · 20 GB 남음")

        composeTestRule.onNodeWithText("Movies").performClick()

        composeTestRule.waitRunningMain(5_000) { spacesShown() == 0 }
    }

    @Test
    fun narrowStrip_hasNoRoomForTheSpace() {
        File(internal, "Movies").mkdir()

        showRoute(compact = true)

        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodesWithText("Movies", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(0, spacesShown())
    }
}
