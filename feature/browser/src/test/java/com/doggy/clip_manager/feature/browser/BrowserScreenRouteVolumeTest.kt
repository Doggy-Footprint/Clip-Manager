package com.doggy.clip_manager.feature.browser

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class BrowserScreenRouteVolumeTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var internal: File
    private lateinit var card: StorageVolume
    private val volumes = MutableStateFlow(emptyList<StorageVolume>())

    @Before
    fun createVolumes() {
        internal = tempFolder.newFolder("emulated-0")
        File(internal, "Music").mkdir()
        card = StorageVolume("SD 카드", tempFolder.newFolder("1A2B-3C4D"))
        File(card.root, "DCIM").mkdir()
        File(card.root, "DCIM/clip.mp4").writeText("card bytes")
        volumes.value = listOf(card)
    }

    private fun showRoute() {
        Shadows.shadowOf(composeTestRule.activity.application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val context = composeTestRule.activity
        val archives = ArchiveRepository()
        val browserViewModel = BrowserViewModel(TestDirFileRepository(internal, volumes), archives, InMemoryListingOptionsStore(), TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles)
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            BrowserScreenRoute(navigator = RecordingNavigator(), viewModel = browserViewModel, operations = operations)
        }
        composeTestRule.waitRunningMain(5_000) { count("Music") > 0 }
    }

    private fun count(text: String): Int = composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().size

    private fun chip(label: String): SemanticsMatcher = hasText(label) and hasClickAction()

    @Test
    fun volume_theCardIsOneChipAwayAndItsFilesCopyToInternalStorage() {
        showRoute()
        composeTestRule.onNode(chip("내장 저장소") and isSelected()).assertExists()

        composeTestRule.onNode(chip("SD 카드")).performClick()

        composeTestRule.waitRunningMain(5_000) { count("DCIM") == 1 }
        composeTestRule.onNode(chip("SD 카드") and isSelected()).assertExists()
        assertEquals(2, count("SD 카드"))

        composeTestRule.onNodeWithText("DCIM").performClick()
        composeTestRule.waitRunningMain(5_000) { count("clip.mp4") == 1 }
        composeTestRule.onNodeWithText("clip.mp4").performTouchInput { longClick() }
        composeTestRule.onNodeWithText("복사").performClick()
        composeTestRule.onNode(chip("내장 저장소")).performClick()
        composeTestRule.waitRunningMain(5_000) { count("Music") == 1 }
        composeTestRule.onNodeWithText("여기에 복사").performClick()

        composeTestRule.waitRunningMain(5_000) { count("clip.mp4") == 1 }
        assertEquals("card bytes", File(internal, "clip.mp4").readText())
        assertEquals("card bytes", File(card.root, "DCIM/clip.mp4").readText())
    }

    @Test
    fun volume_ejectingTheCardWhileInsideItReturnsHomeWithAMessage() {
        showRoute()
        composeTestRule.onNode(chip("SD 카드")).performClick()
        composeTestRule.waitRunningMain(5_000) { count("DCIM") == 1 }

        volumes.value = emptyList()

        composeTestRule.waitRunningMain(5_000) { count("SD 카드 연결이 해제되어 내장 저장소로 돌아왔습니다") == 1 }
        composeTestRule.waitRunningMain(5_000) { count("Music") == 1 && count("DCIM") == 0 }
        assertEquals(0, count("SD 카드"))
        assertEquals(1, count("내장 저장소"))
    }
}
