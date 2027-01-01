package com.doggy.clip_manager.feature.media_grid

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.Actor
import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.TagGender
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w360dp-h640dp")
class MediaGridCardTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val beach = mediaEntry("beach.mp4", sizeBytes = 1_500_000, lengthMs = 65_000)
    private val city = mediaEntry("city.mp4", sizeBytes = 500_000, lengthMs = 5_000)
    private val described = FileInfo(
        "beach",
        tags = listOf(tag(1, "여행"), tag(2, "바다", gender = TagGender.FEMALE)),
        actors = listOf(Actor(1, "이서준")),
    )

    private fun show(
        cards: List<MediaCard>,
        parts: CardParts = CardParts(),
        events: GridEvents = GridEvents(),
        operations: OperationViewModel? = null,
    ) = composeTestRule.setContent {
        MediaGridScreen(
            uiState = MediaGridUiState.Success(cards, parts = parts),
            permissionGranted = true,
            onRequestPermission = {},
            onOpen = {},
            operations = operations,
            events = events,
        )
    }

    private fun operations(): OperationViewModel {
        val archives = ArchiveRepository()
        val context = composeTestRule.activity
        return OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
    }

    private fun assertMissing(text: String) = composeTestRule.onAllNodesWithText(text, substring = true).assertCountEquals(0)

    @Test
    fun card_showsLengthSizeTagsAndActors() {
        show(listOf(MediaCard(beach, described)))

        composeTestRule.onNodeWithText("beach.mp4").assertIsDisplayed()
        composeTestRule.onNodeWithText("1:05 · 1.5 MB", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("여행, ♀ 바다", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("이서준", substring = true).assertIsDisplayed()
    }

    @Test
    fun mergedCard_countsTheOtherFilesAndSumsThem() {
        show(listOf(MediaCard(listOf(CardFile(beach, described), CardFile(city, null)))))

        composeTestRule.onNodeWithText("beach.mp4 외 1개").assertIsDisplayed()
        composeTestRule.onNodeWithText("1:10 · 2.0 MB", substring = true).assertIsDisplayed()
    }

    @Test
    fun partsTurnedOff_areNotOnTheCard() {
        show(listOf(MediaCard(beach, described)), parts = CardParts(thumbnail = false, name = false, size = false))

        assertMissing("beach.mp4")
        assertMissing("MB")
        composeTestRule.onNodeWithText("1:05", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("beach.mp4").assertExists()
    }

    @Test
    fun heart_isBigEnoughToTouchAndReportsItsCard() {
        val marked = mutableListOf<MediaCard>()
        val cards = listOf(MediaCard(beach), MediaCard(city, FileInfo("city", favorite = true)))
        show(cards, events = GridEvents(onFavorite = { marked += it }))

        composeTestRule.onNodeWithContentDescription("beach.mp4 즐겨찾기에 추가").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        composeTestRule.onNodeWithContentDescription("city.mp4 즐겨찾기에서 빼기").performClick()

        assertEquals(cards, marked)
    }

    @Test
    fun heart_isMissingOnAFileWithoutAPathAndWhileSelecting() {
        val operations = operations()
        show(listOf(MediaCard(beach), MediaCard(city.copy(filePath = null))), events = GridEvents(onFavorite = {}), operations = operations)
        composeTestRule.onAllNodesWithContentDescription("즐겨찾기", substring = true).assertCountEquals(1)

        composeTestRule.onNodeWithText("beach.mp4").performTouchInput { longClick() }

        composeTestRule.onAllNodesWithContentDescription("즐겨찾기", substring = true).assertCountEquals(0)
    }

    @Test
    fun selectingAMergedCard_takesAllItsFilesAndTappingItAgainLetsThemGo() {
        val operations = operations()
        show(listOf(MediaCard(listOf(CardFile(beach, null), CardFile(city, null))), MediaCard(mediaEntry("dawn.mp4"))), operations = operations)

        composeTestRule.onNodeWithText("beach.mp4 외 1개").performTouchInput { longClick() }

        assertEquals(listOf("beach.mp4", "city.mp4"), operations.selected.value.map { it.name })
        composeTestRule.onNodeWithText("beach.mp4 외 1개").assertIsSelected()
        composeTestRule.onNodeWithText("dawn.mp4").performClick()
        composeTestRule.onNodeWithText("beach.mp4 외 1개").performClick()
        assertEquals(listOf("dawn.mp4"), operations.selected.value.map { it.name })
        composeTestRule.onNodeWithText("beach.mp4 외 1개").performClick()
        assertEquals(listOf("dawn.mp4", "beach.mp4", "city.mp4"), operations.selected.value.map { it.name })
    }
}
