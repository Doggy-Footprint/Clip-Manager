package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi")
class PlayerAspectModeTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val videoTag = "video"

    private fun videoBounds(mode: AspectMode): DpRect {
        rule.setContent {
            PlayerPaneLayout(
                uiState = harnessBaseState.copy(aspectMode = mode, controlsVisible = false),
                onToggleControls = {},
                onTogglePlayback = {},
                onSkip = {},
                onSeekChange = {},
                onSeekFinished = {},
                videoContent = { modifier -> Box(modifier.testTag(videoTag).background(Color.DarkGray)) },
            )
        }
        return rule.onNodeWithTag(videoTag, useUnmergedTree = true).getUnclippedBoundsInRoot()
    }

    @Test
    fun fill_cropsTheWideVideoToCoverTheSurfaceHeight() {
        assertEquals(DpRect((-71).dp, 0.dp, 1351.dp, 800.dp), videoBounds(AspectMode.FILL))
    }

    @Test
    fun stretch_drawsTheVideoOverTheWholeSurface() {
        assertEquals(DpRect(0.dp, 0.dp, 1280.dp, 800.dp), videoBounds(AspectMode.STRETCH))
    }

    @Test
    fun forcedFourByThree_pillarboxesTheVideo() {
        assertEquals(DpRect(107.dp, 0.dp, 1174.dp, 800.dp), videoBounds(AspectMode.RATIO_4_3))
    }

    @Test
    fun quickMenu_marksTheCurrentModeAndReportsTheChosenOne() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState.copy(aspectMode = AspectMode.STRETCH), calls)
        rule.onNode(desc(Desc.MORE)).performClick()
        rule.waitForIdle()

        rule.onNodeWithText("늘리기").performScrollTo().assertIsSelected()
        rule.onNodeWithText("화면에 맞춤").assertIsNotSelected()
        rule.onNodeWithText("화면 채우기").performScrollTo().performClick()
        rule.onNodeWithText("4:3").performScrollTo().performClick()

        assertEquals(listOf(AspectMode.FILL, AspectMode.RATIO_4_3), calls.aspectModes)
    }

    @Test
    fun preference_remembersTheModeAcrossInstancesAndDefaultsToFit() {
        assertEquals(AspectMode.FIT, AspectModePreference(rule.activity).mode)

        AspectModePreference(rule.activity).mode = AspectMode.RATIO_16_9

        assertEquals(AspectMode.RATIO_16_9, AspectModePreference(rule.activity.applicationContext).mode)
    }
}
