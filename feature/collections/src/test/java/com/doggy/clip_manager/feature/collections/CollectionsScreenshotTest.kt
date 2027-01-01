package com.doggy.clip_manager.feature.collections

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
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.ui.LocalThumbnailLoader
import com.doggy.clip_manager.core.ui.ThumbnailLoader
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Calendar

private const val SIDE = "side"
private const val STORAGE = "/storage/emulated/0"
private const val MEGABYTE = 1_000_000L

private val thumbnails = ThumbnailLoader { file, _ ->
    val shade = if (file.name.endsWith("cbz")) Color.rgb(200, 180, 120) else Color.rgb(70, 110, 140)
    if (file.name == "broken.cbz") null else Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(shade) }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi")
class CollectionsScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = listOf(
        file("Movies/beach.mp4", sizeBytes = 1_400 * MEGABYTE),
        file("Download/만화/아주 긴 이름을 가진 만화책 시리즈 특별 합본 제12권 완결.cbz", sizeBytes = 84 * MEGABYTE),
    )
    private val earlier = listOf(
        file("Documents/계약서.hwp", sizeBytes = 32_000),
        file("Documents/paper.pdf", sizeBytes = 2 * MEGABYTE),
        file("Download/broken.cbz", sizeBytes = 0),
        file("Music/song.mp3", sizeBytes = 5 * MEGABYTE),
        file("photos.zip", sizeBytes = 310 * MEGABYTE, isArchive = true),
    )
    private val recent = Shelf(FileCollection.RECENT, Contents.Found(listOf(FileGroup(FileAge.TODAY, today), FileGroup(FileAge.EARLIER, earlier))))

    private fun file(path: String, sizeBytes: Long, isArchive: Boolean = false): CollectedFile {
        val modified = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 31, 12, 0) }.timeInMillis
        return CollectedFile(File(STORAGE, path), path.substringBeforeLast('/', ""), sizeBytes, modified, isArchive)
    }

    private fun capture(
        name: String,
        width: Dp,
        height: Dp,
        shelf: Shelf = recent,
        dark: Boolean = false,
        granted: Boolean = true,
        openRequest: OpenRequest? = null,
        selected: List<CollectedFile> = emptyList(),
    ) {
        val archives = ArchiveRepository()
        val operations = OperationViewModel(FileOperationRepository(compose.activity, archives), TrashRepository(compose.activity, archives) { 0L })
        compose.setContent {
            ClipTheme(darkTheme = dark, dynamicColor = false) {
                CompositionLocalProvider(LocalThumbnailLoader provides thumbnails) {
                    Surface(Modifier.size(width, height).testTag(SIDE)) {
                        CollectionsScreen(
                            shelf = shelf,
                            onShow = {},
                            permissionGranted = granted,
                            onRequestPermission = {},
                            onRetry = {},
                            openRequest = openRequest,
                            onOpen = {},
                            onOpenFolder = {},
                            onZip = {},
                            operations = operations,
                            compact = width < COMPACT_BELOW,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        if (selected.isNotEmpty()) compose.runOnUiThread { operations.selectAll(selected.map { it.source }) }
        compose.waitForIdle()
        compose.onNodeWithTag(SIDE).captureRoboImage("src/test/screenshots/Collections_$name.png")
    }

    @Test
    fun recent_onAPhone() = capture("phone_portrait", 287.dp, 560.dp)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun recent_besideAViewerOnATabletMarksTheOpenFile() = capture("tablet", 360.dp, 776.dp, openRequest = today.first().request)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun recent_acrossAWholeTabletInTheDark() = capture("tablet_wide_dark", 1184.dp, 776.dp, dark = true)

    @Test
    fun recent_inTheNarrowStrip() = capture("strip", 96.dp, 560.dp)

    @Test
    fun selection_inTheDark() = capture("selection_dark", 287.dp, 400.dp, dark = true, selected = today)

    @Test
    fun noComics_onAPhone() = capture("empty", 287.dp, 400.dp, Shelf(FileCollection.COMICS, Contents.Found(emptyList())))

    @Test
    fun failedQuery_onAPhone() = capture("failed", 287.dp, 400.dp, Shelf(FileCollection.RECENT, Contents.Failed))

    @Test
    fun failedQuery_inTheNarrowStrip() = capture("failed_strip", 96.dp, 400.dp, Shelf(FileCollection.RECENT, Contents.Failed))

    @Test
    fun withoutStorageAccess_onAPhone() = capture("permission", 287.dp, 400.dp, granted = false)

    private companion object {
        val COMPACT_BELOW = 120.dp
    }
}
