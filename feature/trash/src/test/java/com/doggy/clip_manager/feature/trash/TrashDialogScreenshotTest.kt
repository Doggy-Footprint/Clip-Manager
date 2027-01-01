package com.doggy.clip_manager.feature.trash

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.doggy.clip_manager.core.data.operation.TrashEntry
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.util.concurrent.TimeUnit
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi")
class TrashDialogScreenshotTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val now = TimeUnit.DAYS.toMillis(100)

    private val entries = List(40) { index ->
        TrashEntry(
            id = "id-$index",
            name = if (index == 1) "2026년 여름 제주도 가족여행 둘째 날 성산일출봉과 우도에서 찍은 동영상 원본.mp4" else "사진 ${index + 1}.jpg",
            originalParent = "/storage/emulated/0/DCIM/Camera",
            archiveOrigin = null,
            deletedAtMillis = now - TimeUnit.DAYS.toMillis(index % 7L),
            sizeBytes = if (index == 3) null else (index + 1) * 1_234_567L,
        )
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(name: String, dark: Boolean = false) {
        rule.setContent {
            ClipTheme(darkTheme = dark, dynamicColor = false) {
                Surface(Modifier.fillMaxSize()) {
                    TrashDialog(
                        entries = entries,
                        chosen = setOf("id-0", "id-1", "id-30"),
                        busy = false,
                        onChoose = {},
                        onRestore = {},
                        onDeleteForever = {},
                        onEmpty = {},
                        onDismiss = {},
                        now = now,
                    )
                }
            }
        }
        rule.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/TrashDialog_$name.png")
    }

    @Test
    fun manyItemsWithALongName_onAPhone() = capture("phone")

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    fun manyItems_onAPhoneInLandscape() = capture("phoneLandscape")

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun manyItems_onADarkTablet() = capture("tablet_dark", dark = true)
}
