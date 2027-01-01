package com.doggy.clip_manager.core.ui

import androidx.activity.ComponentActivity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h400dp-480dpi")
class ViewerFrameScreenshotTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private fun showImageViewerFrame() {
        composeTestRule.setContent {
            ClipTheme(darkTheme = false, dynamicColor = false) {
                Surface {
                    CompositionLocalProvider(LocalViewerFileActions provides ViewerFileActions({}, {}, {})) {
                        ViewerFrame(ViewerState.Ready(Unit), onClose = {}, title = "IMG_20240101_120000.jpg", actions = {
                            IconButton(onClick = {}) { Icon(Icons.Outlined.Rotate90DegreesCw, contentDescription = null) }
                            IconButton(onClick = {}) { Icon(Icons.Outlined.Info, contentDescription = null) }
                        }) {}
                    }
                }
            }
        }
    }

    @Test
    fun fileMenu_closed() {
        showImageViewerFrame()
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/ViewerFrame_fileMenu_closed.png")
    }

    @Test
    fun fileMenu_open() {
        showImageViewerFrame()
        composeTestRule.onNodeWithContentDescription("파일 메뉴").performClick()
        composeTestRule.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/ViewerFrame_fileMenu_open.png")
    }
}
