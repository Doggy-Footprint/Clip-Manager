package com.doggy.clip_manager.core.operation

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Surface
import com.doggy.clip_manager.core.data.operation.NameChange
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File
import java.time.Duration
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-480dpi")
class NameDialogScreenshotTest {

    private fun capture(darkTheme: Boolean, name: String) {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            ClipTheme(darkTheme = darkTheme, dynamicColor = false) {
                Surface {
                    ZipNameDialog(
                        dir = File("/storage/emulated/0/DCIM/2026년 여름 가족 여행 사진과 동영상 모음"),
                        initialName = "제주도에서 보낸 일주일 동안 찍은 사진과 동영상.zip",
                        onSubmit = { NameChange.AlreadyExists },
                        onDismiss = {},
                    )
                }
            }
        }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(DIALOG_SETTLE_MS))
        captureScreenRoboImage("src/test/screenshots/ZipNameDialog_$name.png")
    }

    @Test
    fun longNameAndFolder_light() = capture(darkTheme = false, name = "light")

    @Test
    fun longNameAndFolder_dark() = capture(darkTheme = true, name = "dark")
}

private const val DIALOG_SETTLE_MS = 500L
