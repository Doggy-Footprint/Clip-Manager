package com.doggy.clip_manager.feature.audioplayer

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.doggy.clip_manager.core.extension.FileInfoEditor
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaKind
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private object LabelledEditor : FileInfoEditor {
    @Composable
    override fun Content(path: String, kind: MediaKind, onDismiss: () -> Unit) {
        TextButton(onClick = onDismiss) { Text("$kind $path") }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-160dpi")
class AudioInfoEditorTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val lesson = audio("lesson.mp3")
    private val bed = AudioTestBed()
    private var playback: AudioPlayback? = null

    @After
    fun end() {
        playback?.close()
    }

    private fun show(request: OpenRequest.File = lesson, editor: FileInfoEditor? = LabelledEditor) {
        playback = rule.setScreen(FakeNavigator(request), FakePlayer(), bed, editor)
        rule.waitForIdle()
    }

    @Test
    fun editing_opensTheEditorForThisFileUntilItIsDismissed() {
        show()

        rule.onNodeWithContentDescription("정보 편집").performClick()
        val editor = rule.onNodeWithText("AUDIO /sdcard/test/audio/lesson.mp3")
        editor.assertExists().performClick()

        editor.assertDoesNotExist()
    }

    @Test
    fun aNewName_showsAsTheTitle() {
        val fingerprint = bed.identified(lesson)
        show()
        rule.onNodeWithText("lesson.mp3").assertExists()

        runBlocking { bed.fileInfo.setAlias(fingerprint, "첫 수업") }
        rule.waitForIdle()

        rule.onNodeWithText("첫 수업").assertExists()
    }

    @Test
    fun withoutAnEditorInTheApp_thereIsNoButton() {
        show(editor = null)

        rule.onNodeWithContentDescription("정보 편집").assertDoesNotExist()
    }

    @Test
    fun aTrackInsideAnArchive_hasNoFileToEdit() {
        show(OpenRequest.File(FileOperationSource.Archived(File("/sdcard/test/album.zip"), "track.mp3")))

        rule.onNodeWithContentDescription("정보 편집").assertDoesNotExist()
    }
}
