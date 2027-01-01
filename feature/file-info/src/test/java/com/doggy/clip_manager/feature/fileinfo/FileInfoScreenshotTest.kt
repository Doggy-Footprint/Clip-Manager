package com.doggy.clip_manager.feature.fileinfo

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.TagGender
import com.doggy.clip_manager.core.model.VoteSide
import com.doggy.clip_manager.core.model.VoteStep
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi")
class FileInfoScreenshotTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val fixture = FileInfoFixture().apply {
        readable(VIDEO, OTHER, IMAGE)
        tag(MediaKind.VIDEO, "바다", VIDEO, OTHER, starred = true)
        tag(MediaKind.VIDEO, "Night View", VIDEO)
        tag(MediaKind.VIDEO, "여행", OTHER, starred = true)
        tag(MediaKind.VIDEO, "가족")
        tag(MediaKind.IMAGE, "김하나", IMAGE, gender = TagGender.FEMALE)
        tag(MediaKind.IMAGE, "이두리", gender = TagGender.MALE, starred = true)
        actor("박세나", VIDEO)
        actor("최네오")
        runBlocking {
            val clip = listOf(infoOf(VIDEO).fingerprint)
            fileInfo.setAlias(clip.single(), "제주 바다")
            fileInfo.setFavorite(clip, MediaKind.VIDEO, true)
            fileInfo.vote(clip, VoteSide.LIKE, VoteStep.PLUS_TEN)
            fileInfo.vote(clip, VoteSide.DISLIKE, VoteStep.PLUS_ONE)
        }
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        rule.setContent { ClipTheme(darkTheme = dark, dynamicColor = false) { Surface(Modifier.fillMaxSize()) { content() } } }
        rule.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/FileInfo_$name.png")
    }

    private fun captureSheet(name: String, path: String, kind: MediaKind, dark: Boolean = false) {
        val viewModel = fixture.sheet()
        capture(name, dark) { FileInfoSheet(viewModel, path, kind) {} }
    }

    private fun captureManager(name: String, dark: Boolean = false) {
        val viewModel = fixture.manager()
        capture(name, dark) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { LabelManager(viewModel, onClose = {}) } }
    }

    @Test
    fun videoSheet_portrait() = captureSheet("sheet_video", VIDEO, MediaKind.VIDEO)

    @Test
    fun imageSheet_portraitDark() = captureSheet("sheet_image_dark", IMAGE, MediaKind.IMAGE, dark = true)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun videoSheet_landscapeDark() = captureSheet("sheet_landscape_dark", VIDEO, MediaKind.VIDEO, dark = true)

    @Test
    fun manager_portrait() = captureManager("manager")

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun manager_landscapeDark() = captureManager("manager_landscape_dark", dark = true)

    private companion object {
        const val VIDEO = "/movies/VID_20240501.mp4"
        const val OTHER = "/movies/other.mp4"
        const val IMAGE = "/pictures/photo.jpg"
    }
}
