package com.doggy.clip_manager.feature.media_grid

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasScrollToIndexAction
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.ui.LocalThumbnailLoader
import com.doggy.clip_manager.core.ui.ThumbnailLoader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class CardImageTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private class Spinner : Drawable(), Animatable {
        var running = false
            private set

        override fun getIntrinsicWidth() = 10

        override fun getIntrinsicHeight() = 10

        override fun draw(canvas: Canvas) = canvas.drawColor(Color.GREEN)

        override fun setAlpha(alpha: Int) = Unit

        override fun setColorFilter(colorFilter: ColorFilter?) = Unit

        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.OPAQUE

        override fun start() {
            running = true
        }

        override fun stop() {
            running = false
        }

        override fun isRunning() = running
    }

    private fun card(name: String, cover: File?) = MediaCard(mediaEntry(name), FileInfo(name, coverPath = cover?.path))

    private fun pixelsOf(tag: String): List<Int> {
        val bounds = composeTestRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInWindow
        val view = composeTestRule.activity.window.decorView
        val screen = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        composeTestRule.runOnUiThread { view.draw(Canvas(screen)) }
        val pixels = IntArray(bounds.width.toInt() * bounds.height.toInt())
        screen.getPixels(pixels, 0, bounds.width.toInt(), bounds.left.toInt(), bounds.top.toInt(), bounds.width.toInt(), bounds.height.toInt())
        return pixels.toList()
    }

    @Test
    fun cover_replacesTheThumbnail() {
        val cover = File("/data/covers/a.png")
        val red = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        composeTestRule.setContent {
            CompositionLocalProvider(LocalThumbnailLoader provides ThumbnailLoader { file, _ -> red.takeIf { file == cover } }) {
                CardImage(card("a.mp4", cover), "a.mp4", Modifier.size(60.dp).testTag("card"))
            }
        }
        composeTestRule.waitForIdle()

        assertEquals(setOf(Color.RED), pixelsOf("card").toSet())
    }

    @Test
    fun animatedCover_runsOnlyWhileTheCardIsOnTheScreen() {
        val spinner = Spinner()
        val cards = listOf(card("clip 0.mp4", File("cover.gif"))) + (1..200).map { card("clip $it.mp4", null) }
        composeTestRule.setContent {
            CompositionLocalProvider(LocalAnimatedCoverLoader provides AnimatedCoverLoader { _, _ -> spinner }) {
                MediaGridScreen(MediaGridUiState.Success(cards), permissionGranted = true, onRequestPermission = {}, onOpen = {})
            }
        }
        composeTestRule.waitRunningMain(5_000) { spinner.isRunning }

        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(200)
        composeTestRule.waitForIdle()
        assertEquals(false, spinner.isRunning)
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        composeTestRule.waitRunningMain(5_000) { spinner.isRunning }
        composeTestRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)

        assertEquals(false, spinner.isRunning)
    }

    @Test
    fun coverThatIsGone_leavesTheCardWithItsOwnPicture() {
        var cover by mutableStateOf<File?>(null)
        composeTestRule.setContent {
            Box(Modifier.padding(top = 200.dp)) { CardImage(card("a.mp4", cover), "a.mp4", Modifier.size(60.dp).testTag("card")) }
        }
        composeTestRule.waitForIdle()
        val withoutACover = pixelsOf("card")
        cover = File(folder.root, "gone.gif")
        composeTestRule.waitForIdle()

        assertEquals(withoutACover, pixelsOf("card"))
        assertTrue(withoutACover.toSet().size > 1)
    }
}
