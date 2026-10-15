package com.doggy.clip_manager.feature.mainlayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** V12 (F13-F15, C16, C18) on PlayerPaneLayout. Assumed names are centralised in PlayerPaneHarness.kt. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi")
class PlayerBookmarkFavoriteUiTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val marks = listOf(bookmark(11, 12_000), bookmark(22, 90_000))

    private fun left(d: String) = rule.onNode(desc(d)).getBoundsInRoot().left

    @Test
    fun topBar_V12_F13_actionOrderIsBookmarkFavoriteEditMore() {
        rule.setPlayer(harnessBaseState, Calls())

        val xs = listOf(Desc.BOOKMARK, Desc.FAVORITE, Desc.EDIT, Desc.MORE).map { left(it) }
        assertEquals("order must be strictly ascending x: $xs", xs.sorted(), xs)
        assertEquals(4, xs.toSet().size)
    }

    @Test
    fun topBar_V12_F13_editHiddenWhenNoStartEditCallbackMoreAlwaysShown() {
        rule.setPlayer(harnessBaseState, Calls(), withEdit = false)
        rule.onAllNodes(desc(Desc.EDIT)).assertCountEquals(0)
        rule.onNode(desc(Desc.MORE)).assertExists()
    }

    @Test
    fun favorite_V12_selectedSemanticsFollowIsFavorite() {
        rule.setPlayer(harnessBaseState.copy(isFavorite = true), Calls())
        rule.onNode(desc(Desc.FAVORITE)).assertIsSelected()
    }

    @Test
    fun favorite_V12_notSelectedWhenNotFavorite() {
        rule.setPlayer(harnessBaseState.copy(isFavorite = false), Calls())
        rule.onNode(desc(Desc.FAVORITE)).assertIsNotSelected()
    }

    @Test
    fun topBar_V12_F13_badgeShowsGigabytesText() {
        rule.setPlayer(harnessBaseState.copy(sizeBytes = 1_610_612_736L), Calls())
        rule.onNodeWithText("1.5 GB", substring = true).assertExists()
    }

    @Test
    fun topBar_V12_F13_badgeShowsMegabytesText() {
        rule.setPlayer(harnessBaseState.copy(sizeBytes = 734_003_200L), Calls())
        rule.onNodeWithText("700.0 MB", substring = true).assertExists()
    }

    @Test
    fun bookmark_V12_F14_tapAddsAtCurrentPositionAndDoesNotOpenSheet() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState.copy(bookmarks = marks), calls)

        rule.onNode(desc(Desc.BOOKMARK)).performClick()

        assertEquals(listOf(65_000L), calls.added)
        rule.onNodeWithText("0:12").assertDoesNotExist()
    }

    @Test
    fun bookmark_V12_F14_longPressOpensSheetWithoutAdding() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState.copy(bookmarks = marks), calls)

        rule.onNode(desc(Desc.BOOKMARK)).performTouchInput { longClick() }
        rule.waitForIdle()

        assertEquals(emptyList<Long>(), calls.added)
        rule.onNodeWithText("0:12").assertExists()
        rule.onNodeWithText("1:30").assertExists()
    }

    @Test
    fun sheet_V12_F14_itemTapSeeksToThatBookmark() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState.copy(bookmarks = marks), calls)
        rule.onNode(desc(Desc.BOOKMARK)).performTouchInput { longClick() }
        rule.waitForIdle()

        rule.onNodeWithText("1:30").performClick()

        assertEquals(listOf(90_000L), calls.sought)
        assertEquals(emptyList<Long>(), calls.removed)
    }

    @Test
    fun sheet_V12_F14_deleteRemovesThatBookmarkById() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState.copy(bookmarks = marks), calls)
        rule.onNode(desc(Desc.BOOKMARK)).performTouchInput { longClick() }
        rule.waitForIdle()

        rule.onAllNodes(desc(Desc.DELETE)).onFirst().performClick()

        assertEquals(listOf(11L), calls.removed)
        assertEquals(emptyList<Long>(), calls.sought)
    }

    @Test
    fun buttons_V12_F15_C18_fingerprintNullDisablesBookmarkAndFavorite() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState.copy(metadataEnabled = false), calls)

        rule.onNode(desc(Desc.BOOKMARK)).assertIsNotEnabled().performClick()
        rule.onNode(desc(Desc.FAVORITE)).assertIsNotEnabled().performClick()

        assertEquals(0, calls.added.size)
        assertEquals(0, calls.favoriteToggles)
    }

    @Test
    fun buttons_V12_F15_fingerprintResolvedEnablesAndFavoriteInvokesToggle() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState.copy(metadataEnabled = true), calls)

        rule.onNode(desc(Desc.BOOKMARK)).assertIsEnabled()
        rule.onNode(desc(Desc.FAVORITE)).assertIsEnabled().performClick()

        assertEquals(1, calls.favoriteToggles)
    }

    @Test
    fun track_V12_F14_oneMarkerPerBookmark() {
        rule.setPlayer(harnessBaseState.copy(bookmarks = marks), Calls())
        rule.onAllNodesWithTag(Desc.MARKER_TAG, useUnmergedTree = true).assertCountEquals(2)
    }

    @Test
    fun track_V12_F14_noBookmarksNoMarkers() {
        rule.setPlayer(harnessBaseState.copy(bookmarks = emptyList()), Calls())
        rule.onAllNodesWithTag(Desc.MARKER_TAG, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun screenshot_V12_C16_viewerTopBarAndSeekButtonsLayout() {
        rule.setPlayer(
            harnessBaseState.copy(bookmarks = marks, isFavorite = true, canSeekBack = true, canSeekForward = true),
            Calls(),
        )
        rule.onRoot().captureRoboImage("src/test/screenshots/PlayerPaneLayout_V12_C16_viewerBars.png")
        assertTrue(rule.onAllNodes(desc(Desc.SEEK_BACK)).fetchSemanticsNodes().isNotEmpty())
    }
}
