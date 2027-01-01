package com.doggy.clip_manager.feature.documentviewer.pdf

import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h854dp-xhdpi")
class PdfViewerScreenshotTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun phonePortrait_theUnreadableSecondPageSaysSo() {
        val cutShort = FakePdfSession(List(3) { PageSize(612, 792) }, unreadablePages = setOf(1))
        composeTestRule.setContent {
            ClipTheme(darkTheme = false, dynamicColor = false) { Surface { PdfViewer(cutShort) } }
        }
        composeTestRule.waitUntilAtLeastOneExists(hasText("이 페이지를 열 수 없습니다"), 5_000)
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/PdfViewer_phonePortrait_unreadablePage.png")
    }
}
