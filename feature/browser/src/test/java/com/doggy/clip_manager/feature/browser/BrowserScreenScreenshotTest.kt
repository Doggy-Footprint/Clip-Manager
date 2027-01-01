package com.doggy.clip_manager.feature.browser

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.doggy.clip_manager.core.data.ListingOptions
import com.doggy.clip_manager.core.data.SortKey
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.model.ChildCount
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.ui.ThumbnailLoader
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.TimeZone

private const val MODIFIED = 1_764_590_400_000L

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-480dpi")
class BrowserScreenScreenshotTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val storage = File("/storage/emulated/0")
    private val movies = File(storage, "Movies")
    private val defaultZone = TimeZone.getDefault()

    @Before
    fun pinTimeZone() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    @After
    fun restoreTimeZone() {
        TimeZone.setDefault(defaultZone)
    }

    private val entries = listOf(
        FileEntry(File(movies, "2025"), isDirectory = true, isVideo = false, modifiedMillis = MODIFIED, children = ChildCount(12, 1)),
        FileEntry(File(movies, "clip.ts"), isDirectory = false, isVideo = true, sizeBytes = 734_003_200L, modifiedMillis = MODIFIED),
        FileEntry(
            File(movies, "a_very_long_recording_name_from_the_family_trip_to_the_mountains_2025.mp4"),
            isDirectory = false,
            isVideo = true,
            sizeBytes = 52_428_800L,
            modifiedMillis = MODIFIED,
        ),
        FileEntry(File(movies, "notes.txt"), isDirectory = false, isVideo = false, sizeBytes = 2_048L, modifiedMillis = MODIFIED),
    )

    @Test
    fun entries() = capture("entries") {
        BrowserScreen(
            uiState = BrowserUiState.Success(currentDir = movies, root = storage, entries = entries),
            permissionGranted = true,
            onRequestPermission = {},
            onEntryClick = {},
            onNavigateUp = {},
        )
    }

    @Test
    fun entriesInTheDark() = capture("entries_dark", dark = true) {
        BrowserScreen(
            uiState = BrowserUiState.Success(currentDir = movies, root = storage, entries = entries),
            permissionGranted = true,
            onRequestPermission = {},
            onEntryClick = {},
            onNavigateUp = {},
        )
    }

    @Test
    fun entriesWithListActions() = captureListActions("list_actions")

    @Test
    @Config(qualifiers = "w1280dp-h800dp-240dpi")
    fun entriesWithListActionsOnATablet() = captureListActions("list_actions_tablet")

    private fun captureListActions(name: String) {
        val archives = ArchiveRepository()
        val context = composeTestRule.activity
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        capture(name) {
            BrowserScreen(
                uiState = BrowserUiState.Success(
                    currentDir = movies,
                    root = storage,
                    entries = entries,
                    options = ListingOptions(sort = SortKey.DATE, descending = true),
                ),
                permissionGranted = true,
                onRequestPermission = {},
                onEntryClick = {},
                onNavigateUp = {},
                operations = operations,
                onOptionsChange = {},
                onSearchChange = {},
            )
        }
    }

    @Test
    fun playingAndSelected() = capturePlayingAndSelected("playing_and_selected", dark = false)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-240dpi")
    fun playingAndSelectedOnATabletInTheDark() = capturePlayingAndSelected("playing_and_selected_tablet_dark", dark = true)

    private fun capturePlayingAndSelected(name: String, dark: Boolean) {
        val archives = ArchiveRepository()
        val context = composeTestRule.activity
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            ClipTheme(darkTheme = dark, dynamicColor = false) {
                Surface {
                    BrowserScreen(
                        uiState = BrowserUiState.Success(currentDir = movies, root = storage, entries = entries),
                        permissionGranted = true,
                        onRequestPermission = {},
                        onEntryClick = {},
                        onNavigateUp = {},
                        playingPath = File(movies, "clip.ts").absolutePath,
                        operations = operations,
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread { operations.beginSelection(FileOperationSource.Local(File(movies, "notes.txt"))) }
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/BrowserScreen_$name.png")
    }

    @Test
    fun grid() {
        val archives = ArchiveRepository()
        val context = composeTestRule.activity
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        val thumbnails = ThumbnailLoader { file, _ ->
            Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).also { it.eraseColor(if (file.name == "clip.ts") 0xFF3F7FBF.toInt() else 0xFFBF7F3F.toInt()) }
        }
        capture("grid") {
            BrowserScreen(
                uiState = BrowserUiState.Success(currentDir = movies, root = storage, entries = entries, layout = EntryLayout.GRID),
                permissionGranted = true,
                onRequestPermission = {},
                onEntryClick = {},
                onNavigateUp = {},
                operations = operations,
                thumbnailLoader = thumbnails,
                onOptionsChange = {},
                onLayoutChange = {},
                onSearchChange = {},
            )
        }
    }

    @Test
    fun favoriteFolders() = capture("bookmarks") {
        BrowserScreen(
            uiState = BrowserUiState.Success(currentDir = movies, root = storage, entries = entries),
            permissionGranted = true,
            onRequestPermission = {},
            onEntryClick = {},
            onNavigateUp = {},
            favorites = FavoriteControls(
                folders = listOf(
                    FavoriteFolder(movies, missing = false),
                    FavoriteFolder(File(storage, "DCIM"), missing = false),
                    FavoriteFolder(File(storage, "Old trip"), missing = true),
                ),
            ),
        )
    }

    @Test
    fun volumes() {
        val card = StorageVolume("SD 카드", File("/storage/1A2B-3C4D"))
        val trip = File(card.root, "DCIM/Trip")
        capture("volumes") {
            BrowserScreen(
                uiState = BrowserUiState.Success(
                    currentDir = trip,
                    root = storage,
                    entries = entries.map { it.copy(file = File(trip, it.file.name)) },
                    volumes = listOf(card, StorageVolume("USB 드라이브", File("/storage/5E6F-7A8B"))),
                ),
                permissionGranted = true,
                onRequestPermission = {},
                onEntryClick = {},
                onNavigateUp = {},
                favorites = FavoriteControls(folders = listOf(FavoriteFolder(movies, missing = false))),
            )
        }
    }

    private val storageEntries = listOf("DCIM", "Download", "Movies").map {
        FileEntry(File(storage, it), isDirectory = true, isVideo = false, modifiedMillis = MODIFIED, children = ChildCount(12, 1))
    }

    @Composable
    private fun StorageRoot() {
        val card = StorageVolume("SD 카드", File("/storage/1A2B-3C4D"))
        BrowserScreen(
            uiState = BrowserUiState.Success(currentDir = storage, root = storage, entries = storageEntries, volumes = listOf(card)),
            permissionGranted = true,
            onRequestPermission = {},
            onEntryClick = {},
            onNavigateUp = {},
            spaces = mapOf(
                storage to StorageSpace(totalBytes = 128_000_000_000L, freeBytes = 18_800_000_000L),
                card.root to StorageSpace(totalBytes = 64_000_000_000L, freeBytes = 60_000_000_000L),
            ),
        )
    }

    @Test
    fun storageRoot() = capture("storage_root") { StorageRoot() }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-240dpi")
    fun storageRootOnATabletInTheDark() = capture("storage_root_tablet_dark", dark = true) { StorageRoot() }

    @Composable
    private fun Favorites(layout: EntryLayout) = BrowserScreen(
        uiState = BrowserUiState.Success(currentDir = movies, root = storage, entries = entries, layout = layout),
        permissionGranted = true,
        onRequestPermission = {},
        onEntryClick = {},
        onNavigateUp = {},
        playingPath = File(movies, "clip.ts").absolutePath,
        favorites = FavoriteControls(paths = setOf(File(movies, "2025").path, File(movies, "clip.ts").path)),
        thumbnailLoader = { _, _ -> null },
    )

    @Test
    fun favoritesInTheList() = capture("favorites_list") { Favorites(EntryLayout.LIST) }

    @Test
    fun favoritesInTheGridInTheDark() = capture("favorites_grid_dark", dark = true) { Favorites(EntryLayout.GRID) }

    @Test
    fun searchResults() = capture("search_results") {
        BrowserScreen(
            uiState = BrowserUiState.Success(currentDir = storage, root = storage, entries = entries),
            permissionGranted = true,
            onRequestPermission = {},
            onEntryClick = {},
            onNavigateUp = {},
            onOptionsChange = {},
            search = FolderSearch(
                query = "trip",
                results = listOf(
                    FileEntry(File(storage, "Trips"), isDirectory = true, isVideo = false, modifiedMillis = MODIFIED, children = ChildCount(3, 0)),
                    FileEntry(File(movies, "trip.ts"), isDirectory = false, isVideo = true, sizeBytes = 1_048_576L, modifiedMillis = MODIFIED),
                    FileEntry(File(storage, "Download/trip-notes.txt"), isDirectory = false, isVideo = false, sizeBytes = 512L),
                ),
                complete = true,
            ),
            onSearchChange = {},
            onSearchFiltersChange = {},
        )
    }

    @Composable
    private fun FilteredSearch(results: List<FileEntry>) = BrowserScreen(
        uiState = BrowserUiState.Success(currentDir = storage, root = storage, entries = entries),
        permissionGranted = true,
        onRequestPermission = {},
        onEntryClick = {},
        onNavigateUp = {},
        onOptionsChange = {},
        search = FolderSearch(
            query = "",
            results = results,
            complete = true,
            filters = SearchFilters(types = setOf(EntryType.VIDEO, EntryType.IMAGE), minSize = MinSize.MB_100),
        ),
        onSearchChange = {},
        onSearchFiltersChange = {},
    )

    @Test
    fun aFilteredSearchThatFoundNothing_inTheDark() = capture("search_filter_empty_dark", dark = true) { FilteredSearch(emptyList()) }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-240dpi")
    fun aFilteredSearch_onATablet() = capture("search_filter_tablet") {
        FilteredSearch(listOf(FileEntry(File(movies, "trip.ts"), isDirectory = false, isVideo = true, sizeBytes = 734_003_200L, modifiedMillis = MODIFIED)))
    }

    @Test
    fun emptyFolder() = capture("empty") {
        BrowserScreen(
            uiState = BrowserUiState.Success(movies, root = storage, entries = emptyList()),
            permissionGranted = true,
            onRequestPermission = {},
            onEntryClick = {},
            onNavigateUp = {},
        )
    }

    @Test
    fun permissionRequired() = capture("permission") {
        BrowserScreen(
            uiState = BrowserUiState.Loading,
            permissionGranted = false,
            onRequestPermission = {},
            onEntryClick = {},
            onNavigateUp = {},
        )
    }

    private fun capture(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        composeTestRule.setContent {
            ClipTheme(darkTheme = dark, dynamicColor = false) { Surface { content() } }
        }
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/BrowserScreen_$name.png")
    }
}
