package com.doggy.clip_manager.feature.fileinfo

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.testing.util.awaitRunningMain
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

private const val SETTLE_MS = 1_000L
private const val TIMEOUT_MS = 5_000L

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi")
class TagDialogScreenshotTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun selected(name: String) = FileOperationSource.Local(File(folder.root, name))

    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun selectionWithAFolder_showsTheKindsTheCountAndTheChosenTags() {
        listOf("album/a.mp4", "album/b.mp4", "photo.jpg").forEach { File(folder.root, it).apply { parentFile?.mkdirs() }.createNewFile() }
        val fixture = FileInfoFixture()
        fixture.tag(MediaKind.VIDEO, "바다", starred = true)
        fixture.tag(MediaKind.VIDEO, "가족")
        val viewModel = fixture.labeling()
        viewModel.start(LabelingPurpose.TAGS, listOf(selected("album"), selected("photo.jpg"), FileOperationSource.Content("content://media/1", "c.mp4")))
        awaitRunningMain(TIMEOUT_MS) { (viewModel.state.value as? Labeling.Choosing)?.counting == false }
        viewModel.chooseKind(MediaKind.VIDEO)
        Label.parse("새 태그")?.let(viewModel::add)

        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent { ClipTheme(dynamicColor = false) { Surface(Modifier.fillMaxSize()) { LabelingFlow(viewModel) {} } } }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(SETTLE_MS))

        captureScreenRoboImage("src/test/screenshots/FileInfo_tag_dialog.png")
    }
}
