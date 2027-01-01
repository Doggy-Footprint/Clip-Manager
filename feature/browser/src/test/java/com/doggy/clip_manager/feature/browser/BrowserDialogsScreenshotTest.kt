package com.doggy.clip_manager.feature.browser

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.model.FileOperationSource
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-480dpi")
class BrowserDialogsScreenshotTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val trip = File("/storage/emulated/0/DCIM/Trip")
    private val numbered = preview(
        RenameForm(texts = mapOf(RenameMode.NUMBER to "여행")),
        "IMG_20250712_101500.jpg" to "여행_001.jpg",
        "IMG_20250712_101733.jpg" to "여행_002.jpg",
        "a_very_long_recording_name_from_the_family_trip_to_the_mountains_2025.mp4" to "여행_003.mp4",
    )
    private val refused = preview(
        RenameForm(mode = RenameMode.CUT_START, texts = mapOf(RenameMode.CUT_START to "IMG_")),
        "IMG_1.jpg" to "1.jpg",
        "notes.txt" to "notes.txt",
        "IMG_.jpg" to "",
        problems = mapOf("IMG_.jpg" to R.string.feature_browser_batch_empty),
    )

    private fun preview(form: RenameForm, vararg names: Pair<String, String>, problems: Map<String, Int> = emptyMap()) =
        RenamePreview(form, names.map { (old, new) -> RenameRow(NewName(File(trip, old), new), problems[old]) })

    @Test
    fun rename_onAPhone() = capture("rename_phone") { Rename(numbered) }

    @Test
    @Config(qualifiers = "+night")
    fun rename_onAPhoneInTheDark() = capture("rename_phone_dark", dark = true) { Rename(numbered) }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-240dpi")
    fun rename_onATablet() = capture("rename_tablet") { Rename(numbered) }

    @Test
    fun rename_withANameThatCannotBeUsed() = capture("rename_refused") { Rename(refused) }

    @Test
    fun rename_inProgress() = capture("rename_progress") { Rename(numbered, RenameProgress(done = 1, total = 3)) }

    @Test
    fun archives_onAPhone() = capture("add_to_archive_phone") { Archives() }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-240dpi")
    fun archives_onATablet() = capture("add_to_archive_tablet") { Archives() }

    @Composable
    private fun Rename(preview: RenamePreview, progress: RenameProgress? = null) = BatchRenameDialog(
        count = preview.rows.size,
        form = preview.form,
        preview = preview,
        applicable = preview.applicable,
        progress = progress,
        undone = null,
        onEdit = {},
        onApply = {},
        onCancel = {},
        onDismiss = {},
    )

    @Composable
    private fun Archives() = ArchiveChoiceDialog(
        ArchiveChoice(
            sources = listOf("a.jpg", "b.jpg").map { FileOperationSource.Local(File(trip, it)) },
            archives = listOf("book 1.cbz", "a_very_long_archive_name_from_the_family_trip_to_the_mountains_2025.zip").map { File(trip, it) },
        ),
        onChoose = {},
        onDismiss = {},
    )

    private fun capture(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        composeTestRule.setContent {
            ClipTheme(darkTheme = dark, dynamicColor = false) { content() }
        }
        composeTestRule.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/BrowserDialogs_$name.png")
    }
}
