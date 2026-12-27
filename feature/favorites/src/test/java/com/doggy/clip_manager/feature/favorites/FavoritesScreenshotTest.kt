package com.doggy.clip_manager.feature.favorites

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.NameChange
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.ui.LocalThumbnailLoader
import com.doggy.clip_manager.core.ui.ThumbnailLoader
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private const val SIDE = "side"
private const val STORAGE = "/storage/emulated/0"

private val thumbnails = ThumbnailLoader { file, _ ->
    val shade = if (file.name.endsWith("jpg")) Color.rgb(200, 180, 120) else Color.rgb(70, 110, 140)
    if (file.name == "broken.mp4") null else Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(shade) }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi")
class FavoritesScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val videos = listOf("beach.mp4", "city at night with a very long name.mp4", "broken.mp4", "trip.mkv").map { media("Movies/$it", MediaKind.VIDEO) }
    private val images = listOf("IMG_1.jpg", "IMG_2.jpg").map { media("DCIM/Camera/$it", MediaKind.IMAGE) }
    private val songs = listOf("song.mp3", "a very long title of a recording from the festival.mp3").map { media("Music/live/$it", MediaKind.AUDIO) }
    private val folders = listOf(FavoriteItem.Folder(File(STORAGE, "Pictures/2024"), "Pictures"), FavoriteItem.Folder(File(STORAGE, "Download"), ""))
    private val everything = videos + images + songs + folders

    private fun media(path: String, kind: MediaKind): FavoriteItem.Media {
        val file = File(STORAGE, path)
        return FavoriteItem.Media(file, file.name, path.substringBeforeLast('/'), path, kind, file.takeUnless { kind == MediaKind.AUDIO })
    }

    private fun capture(
        name: String,
        width: Dp,
        height: Dp,
        shelf: FavoritesShelf?,
        dark: Boolean = false,
        granted: Boolean = true,
        openRequest: OpenRequest? = null,
        selected: List<FavoriteItem> = emptyList(),
    ) {
        val archives = ArchiveRepository()
        val operations = OperationViewModel(FileOperationRepository(compose.activity, archives), TrashRepository(compose.activity, archives) { 0L })
        compose.setContent {
            ClipTheme(darkTheme = dark, dynamicColor = false) {
                CompositionLocalProvider(LocalThumbnailLoader provides thumbnails) {
                    Surface(Modifier.size(width, height).testTag(SIDE)) {
                        FavoritesScreen(
                            shelf = shelf,
                            onShowOnly = {},
                            permissionGranted = granted,
                            onRequestPermission = {},
                            openRequest = openRequest,
                            onOpen = {},
                            onUnfavorite = {},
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
        compose.onNodeWithTag(SIDE).captureRoboImage("src/test/screenshots/Favorites_$name.png")
    }

    @Test
    fun everyKind_besideAPlayerOnATallPhone() = capture("phone_portrait", 287.dp, 320.dp, FavoritesShelf(everything, only = null))

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun everyKind_onALandscapeTabletMarksTheOpenFile() =
        capture("tablet", 360.dp, 776.dp, FavoritesShelf(everything, only = null), openRequest = videos.first().request)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun everyKind_onALandscapeTabletInTheDark() = capture("tablet_dark", 360.dp, 776.dp, FavoritesShelf(everything, only = null), dark = true)

    @Test
    fun everyKind_inTheNarrowStrip() = capture("strip", 96.dp, 352.dp, FavoritesShelf(songs + folders, only = null))

    @Test
    fun selection_inTheNarrowStrip() =
        capture("strip_selection", 96.dp, 352.dp, FavoritesShelf(songs + folders, only = null), selected = listOf(songs.first()))

    @Test
    fun oneKind_withASelectionInTheDark() = capture(
        "folders_selection_dark",
        287.dp,
        320.dp,
        FavoritesShelf(everything, FavoriteSection.FOLDERS),
        dark = true,
        selected = listOf(folders.first()),
    )

    @Test
    fun selection_ofTiles() = capture("selection", 287.dp, 320.dp, FavoritesShelf(everything, only = null), selected = videos.take(2))

    @Test
    fun noFavorites_onAPhone() = capture("empty", 287.dp, 320.dp, FavoritesShelf(emptyList(), only = null))

    @Test
    fun noFavorites_inTheNarrowStrip() = capture("empty_strip", 96.dp, 352.dp, FavoritesShelf(emptyList(), only = null))

    @Test
    fun noFavoritesOfTheKind_onAPhone() = capture("empty_kind", 287.dp, 320.dp, FavoritesShelf(videos, FavoriteSection.AUDIO))

    @Test
    fun withoutStorageAccess_onAPhone() = capture("permission", 287.dp, 320.dp, shelf = null, granted = false)

    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun zipDialog_onAPhone() {
        compose.setContent {
            ClipTheme(darkTheme = false, dynamicColor = false) {
                Surface(Modifier.fillMaxSize()) {
                    ZipNameDialog(File(STORAGE), "즐겨찾기.zip", onSubmit = { NameChange.AlreadyExists }, onDismiss = {})
                }
            }
        }
        compose.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/Favorites_zip_dialog.png")
    }

    private companion object {
        val COMPACT_BELOW = 120.dp
    }
}
