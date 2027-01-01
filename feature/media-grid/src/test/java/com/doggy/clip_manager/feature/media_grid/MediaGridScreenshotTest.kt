package com.doggy.clip_manager.feature.media_grid

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.extension.LocalCompactSideLayer
import com.doggy.clip_manager.core.model.Actor
import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.TagGender
import com.doggy.clip_manager.core.model.Votes
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.repository.TestFileRepository
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import com.doggy.clip_manager.core.ui.LocalThumbnailLoader
import com.doggy.clip_manager.core.ui.ThumbnailLoader
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PHONE)
class MediaGridScreenshotTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val travel = tag(1, "여행", starred = true)
    private val sea = tag(2, "바다")
    private val dance = tag(3, "Dance Cover", gender = TagGender.FEMALE)
    private val actor = Actor(1, "이서준")

    private val choices = LabelChoices(
        tags = listOf(LabelChoice(1, "여행", 12, starred = true), LabelChoice(3, "Dance Cover", 2, TagGender.FEMALE), LabelChoice(2, "바다", 4)),
        actors = listOf(LabelChoice(1, "이서준", 7)),
    )
    private val narrowed = GridFilter(tagRules = mapOf(1L to LabelRule.INCLUDE, 2L to LabelRule.EXCLUDE), actorRules = mapOf(1L to LabelRule.INCLUDE))

    private val picture = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(40, 120, 180)) }

    private fun cards(): List<MediaCard> {
        val beach = mediaEntry("beach_2024-08-15.mp4", sizeBytes = 734_000_000, lengthMs = 754_000)
        val second = mediaEntry("beach_part2.mp4", sizeBytes = 120_000_000, lengthMs = 65_000)
        return listOf(
            MediaCard(listOf(CardFile(beach, FileInfo("a", tags = listOf(travel, sea), actors = listOf(actor))), CardFile(second, null))),
            MediaCard(
                mediaEntry("practice.mp4", sizeBytes = 48_000_000, lengthMs = 187_000),
                FileInfo("b", favorite = true, alias = "안무 연습", votes = Votes(12, 1), tags = listOf(dance), coverPath = "/data/covers/practice.png"),
            ),
            MediaCard(mediaEntry("clip.mp4", sizeBytes = 900_000, lengthMs = 9_000)),
            MediaCard(mediaEntry("clip 10.mp4", sizeBytes = 5_200_000, lengthMs = null), FileInfo("d", actors = listOf(actor, Actor(2, "Kim Hana")))),
        )
    }

    private fun operations(): OperationViewModel {
        val archives = ArchiveRepository()
        val context = composeTestRule.activity
        return OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
    }

    @Composable
    private fun Grid(
        filter: GridFilter = GridFilter(),
        parts: CardParts = CardParts(),
        kind: MediaKind = MediaKind.VIDEO,
        layout: CardLayout = CardLayout.GRID,
        cards: List<MediaCard> = cards(),
        played: Map<String, Played> = emptyMap(),
        resumable: ResumableCard? = null,
        openUris: Set<String> = emptySet(),
        sections: List<CardSection> = emptyList(),
    ) = MediaGridScreen(
        uiState = MediaGridUiState.Success(cards, GridQuery(filter, SortOrder.startingFor(kind)), choices, parts, layout, played, resumable, sections),
        permissionGranted = true,
        onRequestPermission = {},
        onOpen = {},
        kind = kind,
        openUris = openUris,
        operations = operations(),
        filter = filter,
        events = GridEvents(onFavorite = {}),
    )

    private fun captureSide(name: String, size: DpSize, dark: Boolean = false, compact: Boolean = false, content: @Composable () -> Unit) {
        composeTestRule.setContent {
            ClipTheme(darkTheme = dark, dynamicColor = false) {
                CompositionLocalProvider(LocalCompactSideLayer provides compact, LocalThumbnailLoader provides ThumbnailLoader { _, _ -> picture }) {
                    Box(Modifier.size(size).testTag("side")) { Surface(Modifier.size(size)) { content() } }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("side").captureRoboImage("src/test/screenshots/MediaGrid_$name.png")
    }

    @Test
    fun cards_onAPhone() = captureSide("cards_phone", DpSize(360.dp, 560.dp)) { Grid() }

    @Test
    fun cards_onAPhoneInTheDark() = captureSide("cards_phone_dark", DpSize(360.dp, 560.dp), dark = true) { Grid(narrowed) }

    @Composable
    private fun PlayedGrid(layout: CardLayout) {
        val cards = cards()
        val played = Played(positionMs = 80_000, lengthMs = 187_000, atMs = 1)
        Grid(
            cards = cards,
            layout = layout,
            played = mapOf(cards[1].entry.uri to played),
            resumable = ResumableCard(cards[1], played),
            openUris = setOf(cards[2].entry.uri),
        )
    }

    @Test
    fun playedAndOpenedCards_onAPhone() = captureSide("played_phone", DpSize(360.dp, 560.dp)) { PlayedGrid(CardLayout.GRID) }

    @Test
    fun playedAndOpenedRows_inTheDark() = captureSide("played_list_dark", DpSize(304.dp, 440.dp), dark = true) { PlayedGrid(CardLayout.LIST) }

    @Test
    fun cardsWithoutThumbnails() = captureSide("cards_text", DpSize(311.dp, 387.dp)) { Grid(parts = CardParts(thumbnail = false)) }

    private val longName = MediaCard(mediaEntry("2024-08-15 강릉 바다 여행 둘째 날 오후 드론 촬영 원본 part 07.mp4", sizeBytes = 2_100_000_000, lengthMs = 1_805_000))

    @Test
    fun list_onAPhone() = captureSide("list_phone", DpSize(360.dp, 560.dp)) { Grid(layout = CardLayout.LIST, cards = cards() + longName) }

    @Test
    fun list_inTheDarkWithoutThumbnails() = captureSide("list_text_dark", DpSize(311.dp, 387.dp), dark = true) {
        Grid(layout = CardLayout.LIST, parts = CardParts(thumbnail = false), cards = cards() + longName)
    }

    @Test
    fun imagesByMonth_onAPhone() = captureSide("months_phone", DpSize(360.dp, 560.dp)) {
        val photos = List(6) { MediaCard(mediaEntry("IMG_$it.jpg", MediaKind.IMAGE, sizeBytes = 3_000_000)) }
        Grid(kind = MediaKind.IMAGE, cards = photos, sections = listOf(CardSection(YearMonth.of(2026, 12), 0), CardSection(YearMonth.of(2026, 9), 4), CardSection(null, 5)))
    }

    @Test
    fun search_onANarrowSide() = captureSide("search_narrow", DpSize(288.dp, 387.dp)) { Grid(narrowed.copy(search = "바다 여행")) }

    @Test
    fun toolbar_inTheThinStrip() = captureSide("thin", DpSize(96.dp, 352.dp), compact = true) { Grid(narrowed) }

    @Test
    fun search_inTheThinStrip() = captureSide("search_thin", DpSize(96.dp, 352.dp), compact = true) { Grid(GridFilter(search = "여행")) }

    @Test
    @Config(sdk = [35], qualifiers = TABLET)
    fun cards_onATablet() = captureSide("cards_tablet", DpSize(1280.dp, 800.dp)) { Grid(narrowed) }

    @Test
    fun settings_nameTheChosenFolders() {
        val backend = GridBackend()
        runBlocking { backend.settings.update { it.copy(folders = mapOf(MediaKind.VIDEO to setOf("/storage/emulated/0/Movies", "/storage/emulated/0/DCIM"))) } }
        val viewModel = GridSettingsViewModel(backend.media, TestFileRepository(File("/storage/emulated/0")), backend.settings)
        composeTestRule.setContent {
            ClipTheme(darkTheme = false, dynamicColor = false) { Surface(Modifier.fillMaxWidth()) { GridSettings(viewModel) } }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/MediaGrid_settings.png")
    }
}

private const val PHONE = "w360dp-h640dp-480dpi"
private const val TABLET = "w1280dp-h800dp-land-240dpi"
