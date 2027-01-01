package com.doggy.clip_manager.feature.videoplayer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.extension.ClipRange
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.feature.videoplayer.cover.CoverActions
import com.doggy.clip_manager.feature.videoplayer.cover.CoverDialog
import com.doggy.clip_manager.feature.videoplayer.cover.CoverMoment
import com.doggy.clip_manager.feature.videoplayer.cover.CoverStep
import com.doggy.clip_manager.feature.videoplayer.export.ExportFormat
import com.doggy.clip_manager.feature.videoplayer.export.ExportProgress
import com.doggy.clip_manager.feature.videoplayer.export.ExportProgressDialog
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private const val TABLET = "w1280dp-h800dp-160dpi"
private const val PHONE = "w360dp-h640dp-480dpi"
private const val TIMEOUT_MS = 5_000L

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PHONE)
class ExportScreenshotTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val moment = CoverMoment(File("/storage/emulated/0/Movies/여행 1편.mp4"), "clip", 65_000, 185_000, ClipRange(40_000_000, 47_000_000))

    private fun show(darkTheme: Boolean = false, content: @Composable () -> Unit) {
        rule.setContent { ClipTheme(darkTheme = darkTheme, dynamicColor = false) { Surface { content() } } }
        rule.waitForIdle()
    }

    private fun capture(name: String) = captureScreenRoboImage("src/test/screenshots/PlayerExports_$name.png")

    private fun sunset(): File {
        val bitmap = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
        val sky = Paint().apply { shader = LinearGradient(0f, 0f, 0f, 360f, Color.rgb(40, 60, 140), Color.rgb(250, 150, 70), Shader.TileMode.CLAMP) }
        Canvas(bitmap).apply {
            drawPaint(sky)
            drawCircle(320f, 260f, 60f, Paint().apply { color = Color.rgb(255, 230, 150) })
        }
        return temp.newFile("draft.jpg").apply { outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
    }

    private fun showPreview(darkTheme: Boolean) {
        val draft = sunset()
        show(darkTheme) { CoverDialog(moment, CoverStep.Preview(draft), hasCover = false, CoverActions()) }
        rule.waitRunningMain(TIMEOUT_MS) { WindowInspector.getGlobalWindowViews().any(::showsAPicture) }
    }

    private fun showsAPicture(view: View): Boolean = when (view) {
        is ImageView -> view.drawable != null
        is ViewGroup -> (0 until view.childCount).any { showsAPicture(view.getChildAt(it)) }
        else -> false
    }

    @Test
    fun coverChoices_onAPhone() {
        show { CoverDialog(moment, CoverStep.Choosing, hasCover = true, CoverActions()) }
        capture("coverChoices_phone")
    }

    @Test
    @Config(sdk = [35], qualifiers = TABLET)
    fun coverChoices_onATabletInTheDark() {
        show(darkTheme = true) { CoverDialog(moment, CoverStep.Choosing, hasCover = true, CoverActions()) }
        capture("coverChoices_tablet_dark")
    }

    @Test
    fun coverPreview_onAPhoneInTheDark() {
        showPreview(darkTheme = true)
        capture("coverPreview_phone_dark")
    }

    @Test
    @Config(sdk = [35], qualifiers = TABLET)
    fun coverPreview_onATablet() {
        showPreview(darkTheme = false)
        capture("coverPreview_tablet")
    }

    @Test
    fun folderProgress_onAPhone() {
        val progress = ExportProgress(ExportFormat.MP3, "아주 긴 이름을 가진 카메라 영상 20260914_183022_HDR10.mp4", done = 2, total = 12, fraction = 0.4f)
        show { ExportProgressDialog(progress, onCancel = {}, onHide = {}) }
        capture("folderProgress_phone")
    }

    @Test
    @Config(sdk = [35], qualifiers = TABLET)
    fun gifProgress_onATabletInTheDark() {
        show(darkTheme = true) {
            ExportProgressDialog(ExportProgress(ExportFormat.GIF, "여행 1편.mp4", total = 1, fraction = 0.7f), onCancel = {}, onHide = {})
        }
        capture("gifProgress_tablet_dark")
    }
}
