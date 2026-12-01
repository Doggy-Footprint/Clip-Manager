package com.doggy.clip_manager.feature.imageviewer

import android.content.Context
import android.graphics.Bitmap
import android.media.ExifInterface
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImageInfoTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun openInfo(request: OpenRequest.File) {
        val navigator = QueueNavigator().apply { open(request, emptyList()) }
        val viewer = ImageViewer(SourceReader(context, ArchiveRepository()))
        composeTestRule.setContent {
            CompositionLocalProvider(LocalExtensionNavigator provides navigator) {
                viewer.Content(navigator.openState.overlay, Modifier)
            }
        }
        composeTestRule.waitUntilAtLeastOneExists(hasContentDescription(request.source.name), 5_000)
        composeTestRule.onNodeWithContentDescription("정보").performClick()
        composeTestRule.waitUntilAtLeastOneExists(hasText("해상도"), 5_000)
    }

    @Test
    fun info_showsTheNameResolutionAndType() {
        openInfo(pngFile(tempFolder.root, "info.png", 640, 480))

        composeTestRule.onAllNodesWithText("info.png").assertCountEquals(2)
        composeTestRule.onNodeWithText("640 × 480").assertExists()
        composeTestRule.onNodeWithText("image/png").assertExists()
        composeTestRule.onNodeWithText("크기").assertExists()
        composeTestRule.onNodeWithText("촬영한 날짜").assertDoesNotExist()
    }

    @Test
    fun info_showsCameraAndOrientationFromExif() {
        val jpeg = File(tempFolder.root, "shot.jpg")
        jpeg.outputStream().use { Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        ExifInterface(jpeg.path).apply {
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2024:05:06 07:08:09")
            setAttribute(ExifInterface.TAG_MAKE, "Google")
            setAttribute(ExifInterface.TAG_MODEL, "Pixel 8")
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }

        openInfo(OpenRequest.File(FileOperationSource.Local(jpeg)))

        composeTestRule.onNodeWithText("64 × 48").assertExists()
        composeTestRule.onNodeWithText("촬영한 날짜").assertExists()
        composeTestRule.onNodeWithText("Google Pixel 8").assertExists()
        composeTestRule.onNodeWithText("90°").assertExists()
    }
}
