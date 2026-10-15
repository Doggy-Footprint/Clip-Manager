package com.doggy.clip_manager.feature.sidelayer

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.ui.ThumbnailLoader
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * V13 (F16, C17, Q4): one entry per test so counts of the assumed testTags "entryThumbnail"/"entryIcon"
 * identify the rendered branch. Pinned (spec v3): BrowserScreen(thumbnailLoader: ThumbnailLoader);
 * image files are recognised by extension (FileEntry has no image flag in the known shape).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-480dpi")
class BrowserScreenThumbnailTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir = File("/storage/emulated/0/Movies")
    private val loaded = mutableListOf<String>()

    private fun show(entry: FileEntry, shot: String, compact: Boolean = false, loader: suspend (File, Int) -> Bitmap?) {
        rule.setContent {
            ClipTheme(dynamicColor = false) {
                Surface {
                    BrowserScreen(
                        uiState = BrowserUiState.Success(dir, isAtRoot = false, entries = listOf(entry)),
                        permissionGranted = true,
                        compact = compact,
                        onRequestPermission = {},
                        onEntryClick = {},
                        onNavigateUp = {},
                        thumbnailLoader = ThumbnailLoader { f, size ->
                            loaded += f.name
                            loader(f, size)
                        },
                    )
                }
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("src/test/screenshots/BrowserScreen_V13_$shot${if (compact) "_compact" else ""}.png")
    }

    private fun solid(): Bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).also { it.eraseColor(android.graphics.Color.RED) }

    private fun awaitThumbnail() = rule.waitUntil(5_000) {
        rule.onAllNodesWithTag("entryThumbnail", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun assertBranch(thumbnails: Int, icons: Int) {
        rule.onAllNodesWithTag("entryThumbnail", useUnmergedTree = true).assertCountEquals(thumbnails)
        rule.onAllNodesWithTag("entryIcon", useUnmergedTree = true).assertCountEquals(icons)
    }

    private fun videoSuccess(compact: Boolean) {
        show(FileEntry(File(dir, "clip.mp4"), isDirectory = false, isVideo = true), "video_success", compact) { _, _ -> solid() }
        awaitThumbnail()
        assertBranch(thumbnails = 1, icons = 0)
        assertEquals(listOf("clip.mp4"), loaded)
    }

    private fun imageSuccess(compact: Boolean) {
        show(FileEntry(File(dir, "photo.jpg"), isDirectory = false, isVideo = false), "image_success", compact) { _, _ -> solid() }
        awaitThumbnail()
        assertBranch(thumbnails = 1, icons = 0)
        assertEquals(listOf("photo.jpg"), loaded)
    }

    private fun loaderThrows(compact: Boolean) {
        show(FileEntry(File(dir, "broken.mp4"), isDirectory = false, isVideo = true), "loader_failure_throw", compact) { _, _ ->
            throw IllegalStateException("decode failed")
        }
        rule.waitUntil(5_000) { loaded.isNotEmpty() }
        rule.waitForIdle()
        assertBranch(thumbnails = 0, icons = 1)
    }

    private fun loaderNull(compact: Boolean) {
        show(FileEntry(File(dir, "broken2.mp4"), isDirectory = false, isVideo = true), "loader_failure_null", compact) { _, _ -> null }
        rule.waitUntil(5_000) { loaded.isNotEmpty() }
        rule.waitForIdle()
        assertBranch(thumbnails = 0, icons = 1)
    }

    private fun nonMedia(compact: Boolean) {
        show(FileEntry(File(dir, "notes.txt"), isDirectory = false, isVideo = false), "non_media", compact) { _, _ -> solid() }
        rule.waitForIdle()
        assertBranch(thumbnails = 0, icons = 1)
        assertEquals(emptyList<String>(), loaded)
    }

    @Test fun row_V13_video_success_showsThumbnailInsteadOfIcon() = videoSuccess(false)
    @Test fun row_V13_image_success_showsThumbnailInsteadOfIcon() = imageSuccess(false)
    @Test fun row_V13_C17_loaderThrows_fallsBackToEntryIconWithoutCrash() = loaderThrows(false)
    @Test fun row_V13_C17_loaderReturnsNull_fallsBackToEntryIcon() = loaderNull(false)
    @Test fun row_V13_nonMedia_showsEntryIconAndNeverInvokesLoader() = nonMedia(false)

    @Test fun compact_V13_video_success_showsThumbnailInsteadOfIcon() = videoSuccess(true)
    @Test fun compact_V13_image_success_showsThumbnailInsteadOfIcon() = imageSuccess(true)
    @Test fun compact_V13_C17_loaderThrows_fallsBackToEntryIconWithoutCrash() = loaderThrows(true)
    @Test fun compact_V13_C17_loaderReturnsNull_fallsBackToEntryIcon() = loaderNull(true)
    @Test fun compact_V13_nonMedia_showsEntryIconAndNeverInvokesLoader() = nonMedia(true)
}
