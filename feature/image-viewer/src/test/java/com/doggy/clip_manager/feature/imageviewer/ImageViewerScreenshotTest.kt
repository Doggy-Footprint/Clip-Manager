package com.doggy.clip_manager.feature.imageviewer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.extension.FileInfoEditor
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.ViewerBackground
import com.doggy.clip_manager.core.ui.LocalViewerFileActions
import com.doggy.clip_manager.core.ui.ViewerFileActions
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi")
class ImageViewerScreenshotTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val fixture = ImageViewerFixture()

    private object SilentEditor : FileInfoEditor {
        @Composable
        override fun Content(path: String, kind: MediaKind, onDismiss: () -> Unit) = Unit
    }

    private fun seaside(): OpenRequest.File {
        val file = File(tempFolder.root, "IMG_20240501.png")
        val bitmap = Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888)
        val sky = Paint().apply { shader = LinearGradient(0f, 0f, 0f, 260f, Color.rgb(250, 190, 140), Color.rgb(120, 170, 220), Shader.TileMode.CLAMP) }
        Canvas(bitmap).apply {
            drawPaint(sky)
            drawRect(0f, 260f, 600f, 400f, Paint().apply { color = Color.rgb(30, 90, 130) })
        }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return OpenRequest.File(FileOperationSource.Local(file))
    }

    private fun capture(name: String, background: ViewerBackground, pane: DpSize, dark: Boolean, favorite: Boolean) {
        val request = seaside()
        fixture.appSettings.viewerBackground.value = background
        fixture.readable((request.source as FileOperationSource.Local).file.path, "print")
        runBlocking {
            fixture.fileInfo.setAlias("print", ALIAS)
            fixture.fileInfo.setFavorite(listOf("print"), MediaKind.IMAGE, favorite)
        }
        fixture.navigator.open(request)
        composeTestRule.setContent {
            ClipTheme(darkTheme = dark, dynamicColor = false) {
                Surface(Modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalViewerFileActions provides ViewerFileActions({}, {}, {})) {
                        Box(contentAlignment = Alignment.BottomEnd) { fixture.Viewer(Modifier.size(pane), SilentEditor) }
                    }
                }
            }
        }
        composeTestRule.waitUntilAtLeastOneExists(hasText(ALIAS), 5_000)
        composeTestRule.waitUntilAtLeastOneExists(hasContentDescription("IMG_20240501.png"), 5_000)
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/ImageViewer_$name.png")
    }

    @Test
    fun phonePane_onDarkCharcoal() = capture("phone_charcoal", ViewerBackground.DARK_CHARCOAL, PHONE_PANE, dark = true, favorite = true)

    @Test
    fun phonePane_onSoftLight() = capture("phone_softLight", ViewerBackground.SOFT_LIGHT, PHONE_PANE, dark = true, favorite = false)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun tabletPane_onCoolSlate() = capture("tablet_slate", ViewerBackground.COOL_SLATE, TABLET_PANE, dark = false, favorite = false)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun tabletPane_onSoftLight() = capture("tablet_softLight", ViewerBackground.SOFT_LIGHT, TABLET_PANE, dark = false, favorite = true)

    private companion object {
        const val ALIAS = "제주 바다에서 해 질 무렵"
        val PHONE_PANE = DpSize(287.dp, 296.dp)
        val TABLET_PANE = DpSize(823.dp, 776.dp)
    }
}
