package com.doggy.clip_manager.feature.pickdocument

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onNodeWithText
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val LONGER_THAN_THE_DELAY_MS = 1_000L

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi")
class OpeningDialogScreenshotTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(name: String, dark: Boolean) {
        rule.setContent {
            ClipTheme(darkTheme = dark, dynamicColor = false) {
                Surface(Modifier.fillMaxSize()) {}
                OpeningDialog(onCancel = {})
            }
        }
        rule.mainClock.advanceTimeBy(LONGER_THAN_THE_DELAY_MS)
        rule.onNodeWithText("파일 여는 중").assertExists()
        captureScreenRoboImage("src/test/screenshots/OpeningDialog_$name.png")
    }

    @Test
    fun opening_portrait() = capture("phone", dark = false)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun opening_landscapeDark() = capture("tablet_dark", dark = true)
}
