package com.doggy.clip_manager.feature.browser

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.FileOperationSource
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
class BrowserScreenSideSelectionScreenshotTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val storage = File("/storage/emulated/0")
    private val movies = File(storage, "Movies")
    private val entries = listOf(
        FileEntry(File(movies, "2025"), isDirectory = true, isVideo = false),
        FileEntry(File(movies, "clip.ts"), isDirectory = false, isVideo = true, sizeBytes = 734_003_200L),
        FileEntry(File(movies, "trip.mp4"), isDirectory = false, isVideo = true, sizeBytes = 52_428_800L),
        FileEntry(File(movies, "notes.txt"), isDirectory = false, isVideo = false, sizeBytes = 2_048L),
    )

    @Test
    fun selectionBars_onAPhonePortraitSide_fitTheWidth() = capture("phone_portrait", PHONE_PORTRAIT_SIDE_WIDTH, PHONE_PORTRAIT_SIDE_HEIGHT, compact = false)

    @Test
    fun selectionBars_inThePhoneLandscapeStrip_fitTheWidth() = capture("phone_landscape", THIN_SIDE_WIDTH, PHONE_LANDSCAPE_HEIGHT, compact = true)

    @Test
    fun selectionBars_onTheFoldInnerScreenSide_fitTheWidth() = capture("fold_inner", WIDE_SIDE_WIDTH, FOLD_INNER_HEIGHT, compact = false)

    @Test
    fun search_inThePhoneLandscapeStrip_keepsTheFieldAndResults() {
        composeTestRule.setContent {
            ClipTheme(darkTheme = false, dynamicColor = false) {
                Surface(Modifier.size(THIN_SIDE_WIDTH, PHONE_LANDSCAPE_HEIGHT).testTag(SIDE)) {
                    Box {
                        BrowserScreen(
                            uiState = BrowserUiState.Success(currentDir = movies, root = storage, entries = entries),
                            permissionGranted = true,
                            onRequestPermission = {},
                            onEntryClick = {},
                            onNavigateUp = {},
                            compact = true,
                            search = FolderSearch("trip", results = listOf(entries[2]), complete = true),
                            onSearchChange = {},
                            onSearchFiltersChange = {},
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(SIDE).captureRoboImage("src/test/screenshots/BrowserScreen_search_phone_landscape.png")
    }

    private fun capture(name: String, width: Dp, height: Dp, compact: Boolean) {
        val context = composeTestRule.activity
        val archives = ArchiveRepository()
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            ClipTheme(darkTheme = false, dynamicColor = false) {
                Surface(Modifier.size(width, height).testTag(SIDE)) {
                    Box {
                        BrowserScreen(
                            uiState = BrowserUiState.Success(currentDir = movies, root = storage, entries = entries),
                            permissionGranted = true,
                            onRequestPermission = {},
                            onEntryClick = {},
                            onNavigateUp = {},
                            compact = compact,
                            operations = operations,
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread {
            operations.stage(move = false, sources = listOf(FileOperationSource.Local(entries[3].file)))
            operations.beginSelection(FileOperationSource.Local(entries[1].file))
            operations.toggle(FileOperationSource.Local(entries[2].file))
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(SIDE).captureRoboImage("src/test/screenshots/BrowserScreen_selection_$name.png")
    }
}

private const val SIDE = "side"
private val PHONE_PORTRAIT_SIDE_WIDTH = 311.dp
private val PHONE_PORTRAIT_SIDE_HEIGHT = 387.dp
private val THIN_SIDE_WIDTH = 96.dp
private val PHONE_LANDSCAPE_HEIGHT = 352.dp
private val WIDE_SIDE_WIDTH = 360.dp
private val FOLD_INNER_HEIGHT = 700.dp
