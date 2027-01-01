package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val LINE = "자막 한 줄"
private const val LONG_CUE = "이 배는 오늘 밤 자정이 지나면 항구를 떠나서 다시는 돌아오지 않을 겁니다\n그러니 지금 타지 않으면 우리는 여기 남아서 봄이 올 때까지 기다려야 해요"
private const val PHONE = "w360dp-h640dp-480dpi"
private const val PHONE_LANDSCAPE = "w640dp-h360dp-land-480dpi"
private const val SPLIT_SCREEN = "w360dp-h220dp-480dpi"

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi", shadows = [ShadowTrackPlayer::class])
class PlayerSubtitleLookTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val largest = SubtitleLook(SubtitleSize.EXTRA_LARGE, SubtitleColor.YELLOW, background = true)
    private var state by mutableStateOf(harnessBaseState.copy(subtitleText = LINE))

    @Before
    fun resetNativePlayer() = ShadowTrackPlayer.reset()

    private fun show(first: PlayerUiState) {
        state = first
        rule.setContent {
            ClipTheme(dynamicColor = false) {
                PlayerPaneLayout(
                    uiState = state,
                    onToggleControls = {},
                    onTogglePlayback = {},
                    onSkip = {},
                    onSeekChange = {},
                    onSeekFinished = {},
                    videoContent = { modifier -> Box(modifier.fillMaxSize().background(Color.DarkGray)) },
                )
            }
        }
    }

    private fun boundsOf(text: String): DpRect = rule.onNodeWithText(text, useUnmergedTree = true).getBoundsInRoot()

    private fun boundsWith(look: SubtitleLook): DpRect {
        state = state.copy(subtitleLook = look)
        rule.waitForIdle()
        return boundsOf(checkNotNull(state.subtitleText))
    }

    private fun assertReadsInFull(text: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse("the end of the cue is cut off", layouts.single().hasVisualOverflow)
    }

    private fun assertTheLongCueStaysBetweenTheBars(abRepeat: AbRepeat = AbRepeat.Off) {
        show(harnessBaseState.copy(subtitleText = LONG_CUE, subtitleLook = largest, abRepeat = abRepeat))

        SubtitleHeight.entries.forEach { height ->
            val cue = boundsWith(largest.copy(height = height))
            val topBar = rule.onNode(desc(Desc.MORE)).getBoundsInRoot()
            val firstControl = if (abRepeat == AbRepeat.Off) rule.onNode(seekBar) else rule.onNodeWithText("A 시작점", substring = true)
            val bottomBar = firstControl.getBoundsInRoot()
            assertTrue("$height: $cue starts behind the top bar $topBar", cue.top >= topBar.bottom)
            assertTrue("$height: $cue covers the controls $bottomBar", cue.bottom <= bottomBar.top)
            assertReadsInFull(LONG_CUE)
        }
    }

    @Test
    fun everySize_isLargerThanTheOneBefore() {
        show(state)

        val heights = SubtitleSize.entries.map { boundsWith(SubtitleLook(size = it)).height }

        assertEquals(heights.sorted().distinct(), heights)
    }

    @Test
    fun everyHeight_isAboveTheOneBefore_onceTheControlsHide() {
        show(state.copy(controlsVisible = false))

        val bottoms = SubtitleHeight.entries.map { boundsWith(SubtitleLook(height = it)).bottom }

        assertEquals(bottoms.sortedDescending().distinct(), bottoms)
    }

    @Test
    fun aRaisedSubtitle_staysWhereItIsWhenTheControlsShow() {
        show(state.copy(controlsVisible = false, subtitleLook = SubtitleLook(height = SubtitleHeight.HIGH)))
        val alone = boundsOf(LINE)

        state = state.copy(controlsVisible = true)
        rule.waitForIdle()

        assertEquals(alone, boundsOf(LINE))
    }

    @Test
    fun theLongestCueAtTheLargestSize_onATablet_staysBetweenTheBars() = assertTheLongCueStaysBetweenTheBars()

    @Test
    @Config(qualifiers = PHONE)
    fun theLongestCueAtTheLargestSize_onAPhone_staysBetweenTheBars() = assertTheLongCueStaysBetweenTheBars()

    @Test
    @Config(qualifiers = PHONE_LANDSCAPE)
    fun theLongestCueAtTheLargestSize_onAPhoneOnItsSide_staysBetweenTheBars() = assertTheLongCueStaysBetweenTheBars()

    @Test
    @Config(qualifiers = PHONE)
    fun theLongestCueAtTheLargestSize_whileAPartRepeats_staysBetweenTheBars() = assertTheLongCueStaysBetweenTheBars(AbRepeat.Unmarked)

    @Test
    @Config(qualifiers = SPLIT_SCREEN)
    fun inASmallSplitScreenWindow_theCueStillShowsAboveTheControls() {
        show(state.copy(subtitleLook = largest))

        val cue = boundsOf(LINE)

        assertTrue("$cue has no room", cue.height >= 12.dp)
        assertTrue("$cue covers the controls", cue.bottom <= rule.onNode(seekBar).getBoundsInRoot().top)
        assertReadsInFull(LINE)
    }

    @Test
    fun pictureInPicture_keepsItsOwnSizeAndPlace() {
        show(state.copy(pictureInPicture = true))

        assertEquals(boundsWith(SubtitleLook()), boundsWith(largest.copy(height = SubtitleHeight.HIGH)))
    }

    @Test
    fun withSubtitlesOff_theMenuHasNoLookSection() {
        rule.setPlayer(harnessBaseState.copy(tracks = fixtureTracks.copy(subtitle = SubtitleChoice.Off)), Calls())
        rule.onNode(desc(Desc.MORE)).performClick()
        rule.waitForIdle()

        rule.onNodeWithText("자막 싱크").assertDoesNotExist()
        rule.onNodeWithText("자막 크기").assertDoesNotExist()
        rule.onNodeWithText("자막 배경").assertDoesNotExist()
    }

    @Test
    fun theMenu_marksTheCurrentLook_andChangesOneValueAtATime() {
        val calls = Calls()
        val look = SubtitleLook(SubtitleSize.LARGE, SubtitleColor.SKY, background = true, SubtitleHeight.RAISED)
        rule.setPlayer(harnessBaseState.copy(tracks = fixtureTracks, subtitleLook = look), calls)
        rule.onNode(desc(Desc.MORE)).performClick()
        rule.waitForIdle()

        listOf("크게", "하늘색", "조금 위").forEach { rule.onNodeWithText(it).performScrollTo().assertIsSelected() }
        rule.onNodeWithText("자막 배경").performScrollTo().assertIsOn()
        listOf("아주 크게", "노란색", "더 위", "자막 배경").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }

        assertEquals(
            listOf(
                look.copy(size = SubtitleSize.EXTRA_LARGE),
                look.copy(color = SubtitleColor.YELLOW),
                look.copy(height = SubtitleHeight.HIGH),
                look.copy(background = false),
            ),
            calls.subtitleLooks,
        )
    }

    @Test
    fun aSizeChosenInTheMenu_growsTheSubtitleAtOnce_andIsKeptForTheNextStart() {
        val video = temp.newFile("clip.mp4")
        val player = ShownPlayer(rule)
        val embedded = "내장 자막 3"
        player.show(video)
        player.await { player.shows(embedded) }
        val before = boundsOf(embedded).height

        player.chooseInMenu("크게")
        player.await { boundsOf(embedded).height > before }
        val chosen = boundsOf(embedded).height

        player.restartTheApp(video)
        player.await { player.shows(embedded) }

        assertEquals(chosen, boundsOf(embedded).height)
    }

    @Test
    fun screenshot_largestYellowInABoxRaised_onATablet() {
        show(harnessBaseState.copy(subtitleText = LONG_CUE, subtitleLook = largest.copy(height = SubtitleHeight.HIGH)))
        rule.onRoot().captureRoboImage("src/test/screenshots/PlayerSubtitleLook_largest_tablet.png")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun screenshot_largestYellowInABox_onAPhone() {
        show(harnessBaseState.copy(subtitleText = LONG_CUE, subtitleLook = largest))
        rule.onRoot().captureRoboImage("src/test/screenshots/PlayerSubtitleLook_largest_phone.png")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun screenshot_menu_onAPhone() {
        rule.setPlayer(harnessBaseState.copy(tracks = fixtureTracks, subtitleLook = largest), Calls())
        rule.onNode(desc(Desc.MORE)).performClick()
        rule.waitForIdle()
        rule.onNodeWithText("자막 배경").performScrollTo()
        rule.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/PlayerSubtitleLook_menu_phone.png")
    }
}
