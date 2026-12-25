package com.doggy.clip_manager.feature.media_grid

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.TagGender
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-480dpi")
class GridDialogScreenshotTest {
    private val choices = LabelChoices(
        tags = listOf(
            LabelChoice(1, "여행", 12, starred = true),
            LabelChoice(2, "바다", 4),
            LabelChoice(3, "Dance Cover", 2, TagGender.FEMALE),
            LabelChoice(4, "친구들과 함께 찍은 아주 긴 이름의 태그", 1),
        ),
        actors = listOf(LabelChoice(1, "이서준", 7), LabelChoice(2, "Kim Hana", 3)),
    )
    private val narrowed = GridFilter(tagRules = mapOf(1L to LabelRule.INCLUDE, 2L to LabelRule.EXCLUDE), actorRules = mapOf(1L to LabelRule.INCLUDE))
    private val folders = listOf(
        MediaFolder("/storage/emulated/0", depth = 0, files = 25),
        MediaFolder("/storage/emulated/0/DCIM", depth = 1, files = 20),
        MediaFolder("/storage/emulated/0/DCIM/Camera", depth = 2, files = 18),
        MediaFolder("/storage/emulated/0/Movies", depth = 1, files = 5),
    )

    private fun capture(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent { ClipTheme(darkTheme = dark, dynamicColor = false, content = content) }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(DIALOG_SETTLE_MS))
        captureScreenRoboImage("src/test/screenshots/MediaGrid_$name.png")
    }

    @Test
    fun filter_ofVideos() = capture("filter_videos") { LabelFilterDialog(MediaKind.VIDEO, narrowed, choices, {}, {}) }

    @Test
    fun filter_ofImagesInTheDark() = capture("filter_images_dark", dark = true) {
        LabelFilterDialog(MediaKind.IMAGE, narrowed.togglingTag(3, LabelRule.ANY_OF), choices, {}, {})
    }

    @Test
    @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-240dpi")
    fun filter_onATablet() = capture("filter_tablet") { LabelFilterDialog(MediaKind.IMAGE, narrowed, choices, {}, {}) }

    @Test
    fun folders_showTheirPlaceAndHowManyFilesTheyHold() = capture("folders") {
        FolderDialog(
            title = R.string.feature_media_grid_settings_video_folders,
            chosen = setOf("/storage/emulated/0/DCIM"),
            load = { folders },
            nameOf = { it.substringAfterLast('/') },
            onConfirm = {},
            onDismiss = {},
        )
    }
}

private const val DIALOG_SETTLE_MS = 500L
