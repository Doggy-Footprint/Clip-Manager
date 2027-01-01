package com.doggy.clip_manager.feature.audioplayer

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h740dp-420dpi")
class QueueScreenshotTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val broken = audio("02_broken.mp3")
    private val playing = audio("03_playing.mp3")
    private val tracks = QueueTracks(
        inPlayOrder = listOf(
            audio("01_first.mp3"),
            broken,
            playing,
            audio("04_아주 긴 제목이 붙어서 두 줄을 다 쓰고도 도저히 다 들어가지 않는 보너스 트랙의 마지막 이야기.mp3"),
            OpenRequest.File(FileOperationSource.Archived(File("/sdcard/test/work.zip"), "disc2/05_archived.mp3")),
        ),
        unreadable = setOf(broken.mediaId),
    )

    private fun capture(name: String, width: Dp = 360.dp, shuffled: Boolean = false, dark: Boolean = false) {
        rule.setContent {
            ClipTheme(darkTheme = dark, dynamicColor = false) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    QueueList(tracks, playing.mediaId, shuffled, QueueActions({}, { _, _ -> }, {}), Modifier.width(width))
                }
            }
        }
        rule.onRoot().captureRoboImage("src/test/screenshots/Queue_$name.png")
    }

    @Test
    fun phone_marksThePlayingAndTheUnreadableTrack() = capture("phone")

    @Test
    fun phoneDark_whileShuffled_hasNoHandles() = capture("phone_shuffled_dark", shuffled = true, dark = true)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-160dpi")
    fun tablet_usesTheSheetWidth() = capture("tablet", width = 640.dp)
}
