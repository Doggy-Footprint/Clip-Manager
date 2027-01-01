package com.doggy.clip_manager.feature.audioplayer

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.testing.repository.TestAppSettingsRepository
import com.doggy.clip_manager.core.testing.repository.TestFileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private val INTERNAL = File("/storage/emulated/0")
private val CARD = StorageVolume("SD 카드", File("/storage/1234-5678"))

internal fun voiceFolders(settings: TestAppSettingsRepository, volumes: List<StorageVolume> = emptyList()): VoiceFolderViewModel {
    fun entry(path: String, isDirectory: Boolean = true) = FileEntry(File(INTERNAL, path), isDirectory, isVideo = false)
    val entries = mapOf(
        INTERNAL to listOf(entry("Music"), entry("Download"), entry(".hidden"), entry("a.zip", isDirectory = false)),
        File(INTERNAL, "Music") to listOf(entry("Music/10"), entry("Music/2"), entry("Music/ASMR")),
        CARD.root to listOf(FileEntry(File(CARD.root, "voice"), isDirectory = true, isVideo = false)),
    )
    return VoiceFolderViewModel(settings, TestFileRepository(INTERNAL, entries, MutableStateFlow(volumes)))
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h740dp-160dpi")
class VoiceFolderSectionTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val settings = TestAppSettingsRepository()

    private fun show(volumes: List<StorageVolume> = emptyList()) {
        val viewModel = voiceFolders(settings, volumes)
        rule.setContent {
            ClipTheme(dynamicColor = false) {
                Surface(Modifier.width(288.dp)) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                        repeat(30) { Text("다른 설정 $it") }
                        VoiceFolders(viewModel)
                        Text("뒤에 오는 설정")
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun click(text: String) {
        rule.onNodeWithText(text).performClick()
        rule.waitForIdle()
    }

    private fun openPicker() {
        rule.onNodeWithText("폴더 추가").performScrollTo()
        click("폴더 추가")
    }

    @Test
    fun aFolderPickedByWalkingDown_isAddedToTheAppSettings() {
        show()
        openPicker()

        click("Music")
        click("ASMR")
        click("이 폴더 추가")

        assertEquals(listOf("/storage/emulated/0/Music/ASMR"), settings.voiceFolders.value)
        rule.onNodeWithText("내장 저장소/Music/ASMR").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("이 폴더 추가").assertDoesNotExist()
    }

    @Test
    fun thePicker_listsFoldersInNaturalOrderWithoutFilesOrHiddenOnes() {
        show()
        openPicker()

        rule.onNodeWithText("Download").assertIsDisplayed()
        rule.onNodeWithText(".hidden").assertDoesNotExist()
        rule.onNodeWithText("a.zip").assertDoesNotExist()
        rule.onNodeWithText("상위 폴더").assertDoesNotExist()
        click("Music")
        val tops = listOf("2", "10", "ASMR").map { rule.onNodeWithText(it).getUnclippedBoundsInRoot().top }
        assertEquals(tops.sorted(), tops)
        click("상위 폴더")
        rule.onNodeWithText("Download").assertIsDisplayed()
    }

    @Test
    fun withACardInserted_thePickerStartsAtTheVolumes() {
        show(listOf(CARD))
        openPicker()

        rule.onNodeWithText("내장 저장소").assertIsDisplayed()
        rule.onNodeWithText("이 폴더 추가").assertIsNotEnabled()
        click("SD 카드")
        rule.onNodeWithText("voice").assertIsDisplayed()
        rule.onNodeWithText("이 폴더 추가").assertIsEnabled()
        click("상위 폴더")
        rule.onNodeWithText("내장 저장소").assertIsDisplayed()
    }

    @Test
    fun aFolderWithoutFolders_saysSoAndCanBeAdded() {
        show()
        openPicker()
        click("Download")

        rule.onNodeWithText("하위 폴더가 없습니다").assertIsDisplayed()
        click("이 폴더 추가")

        assertEquals(listOf("/storage/emulated/0/Download"), settings.voiceFolders.value)
    }

    @Test
    fun cancelling_addsNothing() {
        show()
        openPicker()

        click("취소")

        assertEquals(emptyList<String>(), settings.voiceFolders.value)
    }

    @Test
    fun aChosenFolder_canBeRemoved() {
        settings.voiceFolders.value = listOf("/storage/emulated/0/Music", "/storage/emulated/0")
        show()
        val remove = rule.onNodeWithContentDescription("Music 목록에서 빼기")
        remove.performScrollTo().assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp)

        remove.performClick()
        rule.waitForIdle()

        assertEquals(listOf("/storage/emulated/0"), settings.voiceFolders.value)
        rule.onNodeWithText("Music").assertDoesNotExist()
        rule.onNodeWithContentDescription("내장 저장소 목록에서 빼기").assertExists()
    }

    @Test
    fun betweenOtherSettingsOnANarrowPhone_everythingStaysInsideTheColumn() {
        settings.voiceFolders.value = listOf("/storage/emulated/0/Download/아주 긴 이름을 가진 폴더 안의 또 다른 긴 이름의 폴더")
        show()

        rule.onNodeWithText("뒤에 오는 설정").performScrollTo().assertIsDisplayed()

        val remove = rule.onNodeWithContentDescription("아주 긴 이름을 가진 폴더 안의 또 다른 긴 이름의 폴더 목록에서 빼기").getUnclippedBoundsInRoot()
        assertTrue("${remove.right}", remove.right <= 272.dp)
    }
}
