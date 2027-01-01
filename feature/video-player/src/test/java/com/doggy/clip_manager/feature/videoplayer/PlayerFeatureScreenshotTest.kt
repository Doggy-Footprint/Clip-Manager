package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.model.ViewerBackground
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private const val TABLET = "w1280dp-h800dp-160dpi"
private const val PHONE = "w360dp-h640dp-480dpi"

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = TABLET)
class PlayerFeatureScreenshotTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val grouped = harnessBaseState.copy(
        title = "여행 영상 2편.mp4",
        groupPlace = GroupPlace(number = 2, count = 3),
        abRepeat = AbRepeat.Range(40_000, 110_000),
        bookmarks = listOf(bookmark(1, 20_000), bookmark(2, 150_000, "해변")),
        subtitleText = "구간 반복 중에도 보이는 자막",
        isPlaying = true,
    )

    private fun captureLayout(name: String, state: PlayerUiState) {
        rule.setPlayer(state, Calls())
        rule.onRoot().captureRoboImage("src/test/screenshots/PlayerFeatures_$name.png")
    }

    private fun captureBookmarks(name: String) {
        rule.setPlayer(grouped.copy(abRepeat = AbRepeat.Off), Calls())
        rule.onNode(desc(Desc.BOOKMARK)).performTouchInput { longClick() }
        rule.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/PlayerFeatures_$name.png")
    }

    private fun captureMergePicker(name: String, darkTheme: Boolean) {
        val fixture = PlayerFixture()
        val folder = File("/storage/emulated/0/Movies/여행")
        fixture.library += (1..4).map { File(folder, "여행 영상 ${it}편.mp4") }
        fixture.library += File("/storage/emulated/0/DCIM/Camera/아주 긴 이름을 가진 카메라 영상 20260914_183022_HDR10.mp4")
        val picker = fixture.mergeViewModel()
        picker.begin(fixture.library.take(3), groupId = 1)
        rule.waitRunningMain(5_000) { picker.found.isNotEmpty() }
        rule.setContent { ClipTheme(darkTheme = darkTheme, dynamicColor = false) { Surface { MergeContent(picker, onResult = {}) } } }
        rule.onRoot().captureRoboImage("src/test/screenshots/PlayerFeatures_$name.png")
    }

    @Test
    fun repeatedRangeInAGroup_onATablet() = captureLayout("repeatedRange_tablet", grouped)

    @Test
    @Config(sdk = [35], qualifiers = PHONE)
    fun repeatedRangeInAGroup_onAPhone() = captureLayout("repeatedRange_phone", grouped)

    @Test
    @Config(sdk = [35], qualifiers = PHONE)
    fun anOpenRangeWithOnlyA_onALightBackground() =
        captureLayout("lightBackground_phone", grouped.copy(abRepeat = AbRepeat.From(40_000), background = ViewerBackground.SOFT_LIGHT))

    @Test
    fun aVideoThatCannotOpen_onALightBackground() =
        captureLayout("lightBackground_openFailed", harnessBaseState.copy(opened = false, background = ViewerBackground.SOFT_LIGHT))

    @Test
    fun bookmarkList_onATablet() = captureBookmarks("bookmarks_tablet")

    @Test
    @Config(sdk = [35], qualifiers = PHONE)
    fun bookmarkList_onAPhone() = captureBookmarks("bookmarks_phone")

    @Test
    fun mergePicker_onATablet() = captureMergePicker("mergePicker_tablet", darkTheme = false)

    @Test
    @Config(sdk = [35], qualifiers = PHONE)
    fun mergePicker_onAPhoneInTheDark() = captureMergePicker("mergePicker_phone_dark", darkTheme = true)

    @Test
    @Config(sdk = [35], qualifiers = PHONE)
    fun quickMenu_onAPhone() {
        rule.setPlayer(
            harnessBaseState.copy(shuffle = true, groupPlace = GroupPlace(1, 3), tracks = fixtureTracks),
            Calls(),
            withFileActions = true,
            fileMenu = FileMenu(onEditInfo = {}, onRename = {}, onMerge = {}, onChangeCover = {}, onSaveScene = {}, onSaveSound = {}),
        )
        rule.onNode(desc(Desc.MORE)).performClick()
        rule.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/PlayerFeatures_quickMenu_phone.png")
    }
}
