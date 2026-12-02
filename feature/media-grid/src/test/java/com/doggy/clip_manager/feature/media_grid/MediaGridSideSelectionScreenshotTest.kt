package com.doggy.clip_manager.feature.media_grid

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h854dp-480dpi")
class MediaGridSideSelectionScreenshotTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val entries = (1..4).map { index ->
        MediaEntry(
            uri = "content://media/external/video/media/$index",
            filePath = "/storage/emulated/0/Movies/clip$index.mp4",
            displayName = "clip$index.mp4",
            kind = MediaKind.VIDEO,
            bucketName = "Movies",
            dateModifiedSeconds = 100L * index,
            durationMs = 12_000,
        )
    }

    @Test
    fun selectionBars_onAPhonePortraitSide_fitTheWidth() = capture("phone_portrait", PHONE_PORTRAIT_SIDE_WIDTH, PHONE_PORTRAIT_SIDE_HEIGHT)

    @Test
    fun selectionBars_inThePhoneLandscapeStrip_fitTheWidth() = capture("phone_landscape", THIN_SIDE_WIDTH, PHONE_LANDSCAPE_HEIGHT)

    @Test
    fun selectionBars_onTheFoldInnerScreenSide_fitTheWidth() = capture("fold_inner", WIDE_SIDE_WIDTH, FOLD_INNER_HEIGHT)

    private fun capture(name: String, width: Dp, height: Dp) {
        val context = composeTestRule.activity
        val archives = ArchiveRepository()
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            ClipTheme(darkTheme = false, dynamicColor = false) {
                Surface(Modifier.size(width, height).testTag(SIDE)) {
                    MediaGridScreen(
                        uiState = MediaGridUiState.Success(entries),
                        permissionGranted = true,
                        onRequestPermission = {},
                        onEntryClick = {},
                        operations = operations,
                        zipDir = File("/storage/emulated/0"),
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread {
            operations.beginSelection(entries[0].toSource())
            operations.toggle(entries[2].toSource())
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(SIDE).captureRoboImage("src/test/screenshots/MediaGridScreen_selection_$name.png")
    }
}

private const val SIDE = "side"
private val PHONE_PORTRAIT_SIDE_WIDTH = 311.dp
private val PHONE_PORTRAIT_SIDE_HEIGHT = 387.dp
private val THIN_SIDE_WIDTH = 96.dp
private val PHONE_LANDSCAPE_HEIGHT = 352.dp
private val WIDE_SIDE_WIDTH = 360.dp
private val FOLD_INNER_HEIGHT = 700.dp
