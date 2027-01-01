package com.doggy.clip_manager.feature.fileinfo

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.TagGender
import com.doggy.clip_manager.core.model.Votes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class FileInfoSheetTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val fixture = FileInfoFixture().apply { readable(VIDEO, OTHER_VIDEO, IMAGE, SONG) }
    private var path by mutableStateOf(VIDEO)
    private var dismissed = 0

    private fun open(path: String, kind: MediaKind) {
        this.path = path
        val viewModel = fixture.sheet()
        rule.setContent { ClipTheme(dynamicColor = false) { FileInfoSheet(viewModel, this.path, kind) { dismissed++ } } }
        rule.waitForIdle()
    }

    private fun tagInput() = rule.onNode(hasSetTextAction() and hasText("태그 입력"))

    private fun actorInput() = rule.onNode(hasSetTextAction() and hasText("배우 이름 입력"))

    private fun attached(name: String) = rule.onNode(hasText(name) and hasContentDescription("떼기"))

    @Test
    fun newTag_isAttachedWhenTheKeyboardConfirmsIt() {
        open(VIDEO, MediaKind.VIDEO)

        tagInput().performTextInput("Sea")
        rule.onNode(hasSetTextAction() and hasText("Sea")).performImeAction()

        attached("Sea").assertIsDisplayed()
        assertEquals(listOf("Sea"), fixture.tagsOn(VIDEO))
        assertEquals(listOf("Sea"), fixture.tagNames(MediaKind.VIDEO))
    }

    @Test
    fun nameThatMatchesAKnownTag_attachesTheKnownTagAsItWasWritten() {
        fixture.tag(MediaKind.VIDEO, "Night View")
        open(VIDEO, MediaKind.VIDEO)

        tagInput().performTextInput("night_view")
        rule.onAllNodesWithContentDescription("추가")[0].performClick()

        attached("Night View").assertIsDisplayed()
        assertEquals(listOf("Night View"), fixture.tagNames(MediaKind.VIDEO))
    }

    @Test
    fun typing_suggestsTagsOfTheSameKindOnlyAndATapAttachesOne() {
        fixture.tag(MediaKind.VIDEO, "Red Sea")
        fixture.tag(MediaKind.VIDEO, "City")
        fixture.tag(MediaKind.IMAGE, "Sea Photo")
        open(VIDEO, MediaKind.VIDEO)
        rule.onNodeWithText("City").assertIsDisplayed()

        tagInput().performTextInput("sea")

        rule.onAllNodesWithText("City").assertCountEquals(0)
        rule.onAllNodesWithText("Sea Photo").assertCountEquals(0)
        rule.onNodeWithText("Red Sea").performClick()
        attached("Red Sea").assertIsDisplayed()
        assertEquals(listOf("Red Sea"), fixture.tagsOn(VIDEO))
    }

    @Test
    fun starredSuggestion_comesBeforeOnesThatAreUsedMore() {
        fixture.tag(MediaKind.VIDEO, "used", OTHER_VIDEO)
        fixture.tag(MediaKind.VIDEO, "star", starred = true)
        open(VIDEO, MediaKind.VIDEO)

        val star = rule.onNodeWithText("star").getBoundsInRoot()
        val used = rule.onNodeWithText("used").getBoundsInRoot()
        assertTrue("$star should be left of $used", star.right < used.left)
    }

    @Test
    fun typingAfterScrollingTheSuggestions_showsTheBestMatch() {
        (10..40).forEach { fixture.tag(MediaKind.VIDEO, "place $it") }
        open(VIDEO, MediaKind.VIDEO)
        rule.onNodeWithText("place 11").performTouchInput { swipeLeft(startX = 0f, endX = -1_500f) }
        rule.waitForIdle()
        rule.onAllNodesWithText("place 10").assertCountEquals(0)

        tagInput().performTextInput("place")

        rule.onNodeWithText("place 10").assertIsDisplayed()
    }

    @Test
    fun attachedTag_isRemovedByATapAndStaysInTheList() {
        fixture.tag(MediaKind.VIDEO, "Sea", VIDEO, OTHER_VIDEO)
        open(VIDEO, MediaKind.VIDEO)

        attached("Sea").performClick()
        rule.waitForIdle()

        assertEquals(emptyList<String>(), fixture.tagsOn(VIDEO))
        assertEquals(listOf("Sea"), fixture.tagsOn(OTHER_VIDEO))
        rule.onNodeWithText("Sea").assertIsDisplayed()
    }

    @Test
    fun gender_isAskedForImagesAndStoredWithTheTag() {
        open(IMAGE, MediaKind.IMAGE)

        rule.onNodeWithText("여성").performClick()
        tagInput().performTextInput("Kim")
        rule.onAllNodesWithContentDescription("추가")[0].performClick()
        rule.waitForIdle()

        assertEquals(listOf("Kim" to TagGender.FEMALE), fixture.infoOf(IMAGE).tags.map { it.name to it.gender })
    }

    @Test
    fun genderAndVotes_areHiddenForAudio() {
        open(SONG, MediaKind.AUDIO)

        tagInput().assertIsDisplayed()
        rule.onAllNodesWithText("여성").assertCountEquals(0)
        rule.onAllNodesWithContentDescription("좋아요").assertCountEquals(0)
    }

    @Test
    fun gender_isHiddenForVideos() {
        open(VIDEO, MediaKind.VIDEO)

        rule.onAllNodesWithText("여성").assertCountEquals(0)
    }

    @Test
    fun actors_areKeptApartFromTags() {
        fixture.actor("Lee", OTHER_VIDEO)
        fixture.tag(MediaKind.VIDEO, "Leek")
        open(VIDEO, MediaKind.VIDEO)

        actorInput().performScrollTo().performTextInput("Park")
        rule.onAllNodesWithContentDescription("추가")[1].performClick()
        rule.onNodeWithText("Lee").performScrollTo().performClick()
        rule.waitForIdle()

        assertEquals(listOf("Lee", "Park"), fixture.actorsOn(VIDEO))
        assertEquals(emptyList<String>(), fixture.tagsOn(VIDEO))
    }

    @Test
    fun vote_addsOneOnATapAndTenOnALongPress() {
        open(VIDEO, MediaKind.VIDEO)
        val like = rule.onNodeWithContentDescription("좋아요").performScrollTo().assertHeightIsAtLeast(48.dp)

        like.performClick()
        like.performTouchInput { longClick() }
        rule.onNodeWithContentDescription("싫어요").performClick()

        rule.onNodeWithText("점수 10").assertIsDisplayed()
        assertEquals(Votes(likes = 11, dislikes = 1), fixture.infoOf(VIDEO).votes)
    }

    @Test
    fun alias_isShownAboveTheFileNameAndAnEmptyOneDeletesIt() {
        open(VIDEO, MediaKind.VIDEO)
        val field = hasSetTextAction() and hasText("목록과 화면에만", substring = true)
        rule.onNodeWithText("저장").assertIsNotEnabled()

        rule.onNode(field).performScrollTo().performTextInput(" Holiday ")
        rule.onNodeWithText("저장").performClick()
        rule.waitForIdle()
        assertEquals("Holiday", fixture.infoOf(VIDEO).alias)
        rule.onNodeWithText("clip.mp4").assertExists()

        rule.onNode(field).performTextReplacement("  ")
        rule.onNodeWithText("저장").performClick()
        rule.waitForIdle()
        assertNull(fixture.infoOf(VIDEO).alias)
    }

    @Test
    fun favorite_isTurnedOnAndOff() {
        open(IMAGE, MediaKind.IMAGE)
        val favorite = rule.onNodeWithContentDescription("즐겨찾기")

        favorite.assertIsOff().performClick()
        favorite.assertIsOn()
        assertTrue(fixture.infoOf(IMAGE).favorite)
        favorite.performClick()
        favorite.assertIsOff()
    }

    @Test
    fun fileThatCannotBeRead_offersNoEditing() {
        open("/gone.mp4", MediaKind.VIDEO)

        rule.onNodeWithText("파일을 읽지 못해 정보를 붙일 수 없습니다").assertIsDisplayed()
        rule.onAllNodesWithContentDescription("즐겨찾기").assertCountEquals(0)
        rule.onNodeWithContentDescription("닫기").performClick()
        assertEquals(1, dismissed)
    }

    @Test
    fun nextFile_replacesTheInformationAndDropsHalfTypedNames() {
        fixture.tag(MediaKind.VIDEO, "first", VIDEO)
        open(VIDEO, MediaKind.VIDEO)
        attached("first").assertIsDisplayed()
        tagInput().performTextInput("half")

        path = OTHER_VIDEO
        rule.waitForIdle()

        rule.onNodeWithText("other.mp4").assertIsDisplayed()
        rule.onAllNodesWithText("half").assertCountEquals(0)
        rule.onAllNodes(hasText("first") and hasContentDescription("떼기")).assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun landscape_leavesTheMediaVisibleAndATapOnItCloses() {
        open(VIDEO, MediaKind.VIDEO)

        val sheet = rule.onNodeWithTag(SIDE_SHEET_TAG).assertIsDisplayed()
        val bounds = sheet.getBoundsInRoot()
        assertEquals(920.dp, bounds.left)
        assertEquals(1280.dp, bounds.right)

        sheet.performTouchInput { click(center) }
        assertEquals(0, dismissed)
        sheet.performTouchInput { click(centerLeft.copy(x = -200f)) }
        rule.waitForIdle()
        assertEquals(1, dismissed)
    }

    private companion object {
        const val VIDEO = "/movies/clip.mp4"
        const val OTHER_VIDEO = "/movies/other.mp4"
        const val IMAGE = "/pictures/photo.jpg"
        const val SONG = "/music/song.mp3"
    }
}
