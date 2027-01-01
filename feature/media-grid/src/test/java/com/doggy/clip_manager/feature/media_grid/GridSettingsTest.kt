package com.doggy.clip_manager.feature.media_grid

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestFileRepository
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp")
@OptIn(ExperimentalTestApi::class)
class GridSettingsTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>(effectContext = StandardTestDispatcher())

    private val backend = GridBackend(
        mediaEntry("a.mp4", path = "/storage/emulated/0/Movies/a.mp4"),
        mediaEntry("b.mp4", path = "/storage/emulated/0/Movies/trip/b.mp4"),
        mediaEntry("c.mp4", path = "/storage/ABCD-1234/DCIM/c.mp4"),
        mediaEntry("song.mp3", MediaKind.AUDIO, path = "/storage/emulated/0/Music/song.mp3"),
        mediaEntry("photo.jpg", MediaKind.IMAGE, path = "/storage/emulated/0/Pictures/photo.jpg"),
    )

    private fun stored(): MediaGridSettings = runBlocking { backend.settings.settings.first() }

    private fun show() {
        val card = StorageVolume("SD 카드", File("/storage/ABCD-1234"))
        val files = TestFileRepository(File("/storage/emulated/0"), removableVolumes = MutableStateFlow(listOf(card)))
        val viewModel = GridSettingsViewModel(backend.media, files, backend.settings)
        composeTestRule.setContent { ClipTheme { Surface(Modifier.fillMaxWidth()) { GridSettings(viewModel) } } }
    }

    private fun folder(name: String): SemanticsNodeInteraction {
        val row = hasText(name) and isToggleable()
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(row)
        return composeTestRule.onNode(row)
    }

    private fun awaitFolders() = composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodes(isToggleable()).fetchSemanticsNodes().size > 1 }

    @Test
    fun wholeLibrary_isNotReadOnTheMainThread() {
        val readOnMain = mutableListOf<Boolean>()
        val watched = GridBackend { _ ->
            readOnMain += Looper.myLooper() == Looper.getMainLooper()
            emptyList()
        }
        val viewModel = GridSettingsViewModel(watched.media, TestFileRepository(File("/storage/emulated/0")), watched.settings)

        runBlocking { viewModel.foldersWith(MediaKind.VIDEO, emptySet()) }

        assertEquals(listOf(false), readOnMain)
    }

    @Test
    fun cardParts_areTurnedOffOneByOne() {
        show()

        composeTestRule.onNodeWithText("썸네일").assertIsSelected().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("크기").assertIsSelected().performClick()
        composeTestRule.waitForIdle()

        assertEquals(CardParts(thumbnail = false, name = true, size = false), stored().card)
    }

    @Test
    fun severalFolders_areChosenForOneTabAndTakenBack() {
        show()
        composeTestRule.onAllNodesWithText("모든 폴더").assertCountEquals(3)
        composeTestRule.onAllNodesWithText("고르기").onFirst().performClick()
        awaitFolders()

        folder("모든 폴더").assertIsOn()
        composeTestRule.onAllNodesWithText("Music").assertCountEquals(0)
        folder("trip").performClick()
        folder("SD 카드").performClick()
        folder("모든 폴더").assertIsOff()
        composeTestRule.onNodeWithText("확인").performClick()
        composeTestRule.waitForIdle()

        assertEquals(mapOf(MediaKind.VIDEO to setOf("/storage/emulated/0/Movies/trip", "/storage/ABCD-1234")), stored().folders)
        composeTestRule.onNodeWithText("trip, SD 카드").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("고르기").onFirst().performClick()
        awaitFolders()
        folder("모든 폴더").performClick()
        composeTestRule.onNodeWithText("확인").performClick()
        composeTestRule.waitForIdle()
        assertEquals(emptySet<String>(), stored().foldersOf(MediaKind.VIDEO))
    }

    @Test
    fun imageTab_hasItsOwnFolders() {
        show()

        composeTestRule.onAllNodesWithText("고르기").onLast().performClick()
        awaitFolders()
        composeTestRule.onAllNodesWithText("trip").assertCountEquals(0)
        folder("Pictures").performClick()
        composeTestRule.onNodeWithText("확인").performClick()
        composeTestRule.waitForIdle()

        assertEquals(mapOf(MediaKind.IMAGE to setOf("/storage/emulated/0/Pictures")), stored().folders)
    }

    @Test
    fun cancel_keepsTheChosenFolders() {
        runBlocking { backend.settings.update { it.copy(folders = mapOf(MediaKind.AUDIO to setOf("/storage/emulated/0/Gone"))) } }
        show()
        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodesWithText("Gone").fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNodeWithText("Gone").assertIsDisplayed()

        composeTestRule.onAllNodesWithText("고르기")[1].performClick()
        awaitFolders()
        folder("Gone").assertIsOn().performClick()
        folder("내장 저장소").performClick()
        composeTestRule.onNodeWithText("취소").performClick()

        assertEquals(setOf("/storage/emulated/0/Gone"), stored().foldersOf(MediaKind.AUDIO))
    }
}
