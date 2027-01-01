package com.doggy.clip_manager.feature.cleanup

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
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
import com.doggy.clip_manager.core.model.StoredFile
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.ui.LocalThumbnailLoader
import com.doggy.clip_manager.core.ui.ThumbnailLoader
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SIDE = "side"
private const val STORAGE = "/storage/emulated/0"
private const val NOON_OF_2026_12_03 = 1_796_266_800_000L

internal val shadedThumbnails = ThumbnailLoader { file, _ ->
    Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(if (file.name.endsWith("jpg")) Color.rgb(200, 180, 120) else Color.rgb(70, 110, 140)) }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi")
class CleanupScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val files = listOf(
        stored("Movies/여행/2026년 여름 제주도 가족 여행 원본 영상 편집 전 최종본.mkv", 8_400),
        stored("Download/installer-package.iso", 4_700),
        stored("DCIM/Camera/VID_20261203.mp4", 1_250),
        stored("Comics/전집 1권.cbz", 640),
        stored("Music/live/festival.flac", 310),
        stored("Documents/도면.pdf", 140),
        stored("DCIM/Camera/IMG_1.jpg", 90),
    )
    private val report = StorageReport.of(files)

    private fun stored(path: String, megabytes: Long) = StoredFile(File(STORAGE, path), megabytes * MEGABYTE, NOON_OF_2026_12_03)

    private fun capture(
        name: String,
        width: Dp,
        height: Dp,
        state: ReportState = ReportState.Ready(report),
        only: StorageType? = null,
        dark: Boolean = false,
        granted: Boolean = true,
        openFile: File? = null,
        selected: List<StoredFile> = emptyList(),
    ) {
        val archives = ArchiveRepository()
        val operations = OperationViewModel(FileOperationRepository(compose.activity, archives), TrashRepository(compose.activity, archives) { 0L })
        compose.setContent {
            ClipTheme(darkTheme = dark, dynamicColor = false) {
                CompositionLocalProvider(LocalThumbnailLoader provides shadedThumbnails) {
                    Surface(Modifier.size(width, height).testTag(SIDE)) {
                        CleanupScreen(
                            state = state,
                            only = only,
                            onShowOnly = {},
                            onRetry = {},
                            permissionGranted = granted,
                            onRequestPermission = {},
                            openFile = openFile,
                            onOpen = { _, _ -> },
                            folderOf = { it.parent.orEmpty().removePrefix("$STORAGE/") },
                            operations = operations,
                            compact = width < COMPACT_BELOW,
                            duplicatesEntry = { DuplicatesEntry(DuplicatesState(), width < COMPACT_BELOW) {} },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        if (selected.isNotEmpty()) compose.runOnUiThread { operations.selectAll(selected.map { it.source }) }
        compose.waitForIdle()
        compose.onNodeWithTag(SIDE).captureRoboImage("src/test/screenshots/Cleanup_$name.png")
    }

    @Test
    fun report_onAPhone() = capture("phone", 287.dp, 620.dp)

    @Test
    fun report_besideAPlayerOnATallPhone() = capture("phone_half", 287.dp, 320.dp, selected = files.take(2))

    @Test
    fun report_inTheNarrowStrip() = capture("strip", 96.dp, 620.dp)

    @Test
    fun selection_inTheNarrowStrip() = capture("strip_selection", 96.dp, 352.dp, selected = files.take(1))

    @Test
    fun selection_onAPhoneInTheDark() = capture("selection_dark", 287.dp, 620.dp, dark = true, selected = files.take(2))

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun report_besideAViewerOnATablet() = capture("tablet", 360.dp, 776.dp, openFile = files[2].file)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun report_overTheWholeTablet() = capture("tablet_full", 1180.dp, 776.dp)

    @Test
    fun noLargeFileOfTheType_onAPhone() =
        capture("empty", 287.dp, 420.dp, state = ReportState.Ready(StorageReport.of(files.drop(6))), only = StorageType.VIDEO)

    @Test
    fun failedRead_onAPhone() = capture("failed", 287.dp, 320.dp, state = ReportState.Failed)

    @Test
    fun withoutStorageAccess_onAPhone() = capture("permission", 287.dp, 320.dp, state = ReportState.Loading, granted = false)

    private companion object {
        val COMPACT_BELOW = 120.dp
    }
}
