package com.doggy.clip_manager.feature.imageviewer

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.designsystem.theme.color
import com.doggy.clip_manager.core.extension.FileInfoEditor
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.ViewerBackground
import com.doggy.clip_manager.core.ui.LocalViewerFileActions
import com.doggy.clip_manager.core.ui.ViewerFileActions
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w900dp-h640dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImageViewerAppearanceTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val fixture = ImageViewerFixture()

    private object SilentEditor : FileInfoEditor {
        @Composable
        override fun Content(path: String, kind: MediaKind, onDismiss: () -> Unit) = Unit
    }

    private fun showTitled(alias: String, request: OpenRequest.File, width: Dp, height: Dp): Map<ViewerBackground, Color> {
        val path = (request.source as FileOperationSource.Local).file.path
        fixture.readable(path, "print")
        runBlocking {
            fixture.fileInfo.setAlias("print", alias)
            fixture.fileInfo.setFavorite(listOf("print"), MediaKind.IMAGE, true)
        }
        fixture.navigator.open(request)
        val colors = mutableMapOf<ViewerBackground, Color>()
        composeTestRule.setContent {
            ViewerBackground.entries.forEach { colors[it] = it.color() }
            CompositionLocalProvider(LocalViewerFileActions provides ViewerFileActions({}, {}, {})) {
                fixture.Viewer(Modifier.size(width, height), editor = SilentEditor)
            }
        }
        composeTestRule.waitUntilAtLeastOneExists(hasText(alias), 5_000)
        return colors
    }

    private fun control(description: String) = composeTestRule.onNodeWithContentDescription(description)

    private fun windowPixels(): Bitmap {
        composeTestRule.waitForIdle()
        val root = composeTestRule.activity.window.decorView
        return Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
    }

    private fun Bitmap.strongestContrastWith(background: Color, area: Rect): Float =
        (area.top.toInt() until area.bottom.toInt()).maxOf { y ->
            (area.left.toInt() until area.right.toInt()).maxOf { x -> contrast(Color(getPixel(x, y)), background) }
        }

    private fun contrast(one: Color, other: Color): Float {
        val (darker, lighter) = listOf(one.luminance(), other.luminance()).sorted()
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    private fun assertReadableOnEveryBackground(colors: Map<ViewerBackground, Color>, vararg contents: SemanticsNodeInteraction) {
        for ((choice, color) in colors) {
            fixture.appSettings.viewerBackground.value = choice
            val window = windowPixels()
            val corner = control("뒤로").fetchSemanticsNode().boundsInWindow.topLeft
            assertEquals("$choice fills the viewer", color.toArgb(), window.getPixel(corner.x.toInt() + 1, corner.y.toInt() + 1))
            for (content in contents) {
                val node = content.fetchSemanticsNode()
                val contrast = window.strongestContrastWith(color, node.boundsInWindow)
                assertTrue("$choice gives ${node.config} a contrast of $contrast", contrast >= READABLE_CONTRAST)
            }
        }
    }

    @Test
    fun titleAndControls_stayReadableOnEveryBackground() {
        val colors = showTitled("제주 바다", pngFile(tempFolder.root, "a.png", 300, 200), 823.dp, 600.dp)

        assertReadableOnEveryBackground(colors, composeTestRule.onNodeWithText("제주 바다"), *CONTROLS.map(::control).toTypedArray())
    }

    @Test
    fun theReasonAnImageDoesNotOpen_staysReadableOnEveryBackground() {
        val broken = File(tempFolder.root, "broken.png").apply { writeBytes(ByteArray(0)) }
        val colors = showTitled("제주 바다", OpenRequest.File(FileOperationSource.Local(broken)), 823.dp, 600.dp)
        composeTestRule.waitUntilAtLeastOneExists(hasText("이미지", substring = true), 5_000)

        assertReadableOnEveryBackground(colors, composeTestRule.onNodeWithText("이미지", substring = true))
    }

    @Test
    fun besideTheRailOfAPhone_everyControlKeepsItsTouchTargetAndTheTitleItsRoom() {
        showTitled("제주 바다에서 해 질 무렵에 찍은 사진", pngFile(tempFolder.root, "a.png", 300, 200), PHONE_PANE_WIDTH, 284.dp)
        val density = composeTestRule.density
        val targets = CONTROLS.map { control(it).fetchSemanticsNode().touchBoundsInRoot }
        val pane = with(density) { Rect(0f, 0f, PHONE_PANE_WIDTH.toPx(), 284.dp.toPx()) }

        for ((index, target) in targets.withIndex()) {
            assertTrue("${CONTROLS[index]} is inside the pane: $target", pane.contains(target.topLeft) && target.right <= pane.right && target.bottom <= pane.bottom)
            assertTrue("${CONTROLS[index]} is large enough: $target", with(density) { minOf(target.width, target.height).toDp() } >= 48.dp)
            assertTrue("${CONTROLS[index]} overlaps no other control", targets.drop(index + 1).none { it.overlaps(target) })
        }
        val title = composeTestRule.onNodeWithText("제주 바다", substring = true).fetchSemanticsNode().boundsInRoot
        assertTrue("the title is $title", with(density) { title.width.toDp() } >= 120.dp)
    }

    @Test
    fun inAWideLayout_theControlsStayBesideTheTitle() {
        showTitled("제주 바다", pngFile(tempFolder.root, "a.png", 300, 200), 471.dp, 264.dp)

        val rows = CONTROLS.map { control(it).fetchSemanticsNode().boundsInRoot.center.y }.toSet()

        assertEquals("rows of controls: $rows", 1, rows.size)
        composeTestRule.waitUntilAtLeastOneExists(hasContentDescription("a.png"), 5_000)
    }

    private companion object {
        const val READABLE_CONTRAST = 4.5f
        val PHONE_PANE_WIDTH = 287.dp
        val CONTROLS = listOf("뒤로", "즐겨찾기", "태그, 배우, 별칭 편집", "회전", "정보", "파일 메뉴")
    }
}
