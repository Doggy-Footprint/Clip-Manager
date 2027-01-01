package com.doggy.clip_manager.feature.fileinfo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.TagGender
import com.doggy.clip_manager.core.testing.compose.assertAboveKeyboard
import com.doggy.clip_manager.core.testing.compose.showKeyboardUnderDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LabelManagerTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val fixture = FileInfoFixture().apply { readable(FIRST, SECOND, PHOTO) }

    private fun openManager() {
        val viewModel = fixture.manager()
        rule.setContent { ClipTheme(dynamicColor = false) { LabelManagerEntry(viewModel) } }
        rule.onNodeWithText("태그와 배우 관리").performClick()
        rule.waitForIdle()
    }

    private fun choose(name: String, action: String) {
        rule.onNodeWithContentDescription("$name 메뉴").performClick()
        rule.onNodeWithText(action).performClick()
        rule.waitForIdle()
    }

    private fun tab(name: String) = rule.onNode(hasText(name) and isSelectable())

    @Test
    fun eachKindAndActors_haveTheirOwnListWithUseCounts() {
        fixture.tag(MediaKind.VIDEO, "Sea", FIRST, SECOND)
        fixture.tag(MediaKind.IMAGE, "Face", PHOTO, gender = TagGender.MALE)
        fixture.actor("Kim", FIRST)
        openManager()

        rule.onNodeWithText("Sea").assertIsDisplayed()
        rule.onNodeWithText("파일 2개").assertIsDisplayed()
        rule.onAllNodesWithText("Face").assertCountEquals(0)

        tab("이미지").performClick()
        rule.onNodeWithText("Face").assertIsDisplayed()
        rule.onNodeWithContentDescription("남성").assertExists()
        tab("음성").performClick()
        rule.onNodeWithText("아직 없습니다. 파일에 붙이면 여기에 나옵니다").assertIsDisplayed()
        tab("배우").performClick()
        rule.onNodeWithText("Kim").assertIsDisplayed()
        rule.onAllNodesWithContentDescription("별표").assertCountEquals(0)
    }

    @Test
    fun star_movesTheTagToTheTop() {
        fixture.tag(MediaKind.VIDEO, "Often", FIRST, SECOND)
        fixture.tag(MediaKind.VIDEO, "Rare", FIRST)
        openManager()

        rule.onAllNodesWithContentDescription("별표")[1].performClick()
        rule.waitForIdle()

        val rare = rule.onNodeWithText("Rare").getBoundsInRoot()
        val often = rule.onNodeWithText("Often").getBoundsInRoot()
        assertTrue("$rare should be above $often", rare.bottom <= often.top)
        assertEquals(listOf("Rare", "Often"), fixture.tagNames(MediaKind.VIDEO))
    }

    @Test
    fun search_ignoresCaseAndUnderscores() {
        fixture.tag(MediaKind.VIDEO, "Night View")
        fixture.tag(MediaKind.VIDEO, "Sea")
        openManager()

        rule.onNode(hasSetTextAction()).performTextInput("night_")
        rule.onNodeWithText("Night View").assertIsDisplayed()
        rule.onAllNodesWithText("Sea").assertCountEquals(0)
        rule.onNode(hasSetTextAction()).performTextReplacement("zzz")
        rule.onNodeWithText("찾는 이름이 없습니다").assertIsDisplayed()
    }

    @Test
    fun rename_changesTheNameOnEveryFile() {
        fixture.tag(MediaKind.VIDEO, "Seaa", FIRST, SECOND)
        openManager()

        choose("Seaa", "이름 바꾸기")
        rule.onNodeWithText("바꾸기").assertIsNotEnabled()
        rule.onNode(hasSetTextAction() and hasText("Seaa")).performTextReplacement("Sea")
        rule.onNodeWithText("바꾸기").performClick()
        rule.waitForIdle()

        assertEquals(listOf("Sea"), fixture.tagsOn(FIRST))
        assertEquals(listOf("Sea"), fixture.tagsOn(SECOND))
        rule.onNodeWithText("Sea").assertIsDisplayed()
    }

    @Test
    fun renameToAnotherTagsName_saysThatBothBecomeOne() {
        fixture.tag(MediaKind.VIDEO, "Seaa", FIRST)
        fixture.tag(MediaKind.VIDEO, "Sea", SECOND)
        openManager()

        choose("Seaa", "이름 바꾸기")
        rule.onNode(hasSetTextAction() and hasText("Seaa")).performTextReplacement("SEA")
        rule.onNodeWithText("‘Sea’ 이름이 이미 있습니다. 바꾸면 하나로 합쳐집니다", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("합치기").performClick()
        rule.waitForIdle()

        assertEquals(listOf("SEA"), fixture.tagNames(MediaKind.VIDEO))
        assertEquals(listOf("SEA"), fixture.tagsOn(SECOND))
    }

    @Test
    fun merge_movesTheFilesToTheChosenActor() {
        fixture.actor("Kim A", FIRST, SECOND)
        fixture.actor("Kim B", FIRST)
        openManager()
        tab("배우").performClick()

        choose("Kim A", "다른 이름과 합치기")
        rule.onNodeWithText("합치기").assertIsNotEnabled()
        tab("Kim B").performClick()
        rule.onNodeWithText("파일 2개가 ‘Kim B’로 바뀌고 ‘Kim A’는 사라집니다").assertIsDisplayed()
        rule.onNodeWithText("합치기").performClick()
        rule.waitForIdle()

        assertEquals(listOf("Kim B"), fixture.actorNames())
        assertEquals(listOf("Kim B"), fixture.actorsOn(FIRST))
        assertEquals(listOf("Kim B"), fixture.actorsOn(SECOND))
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun mergeAmongManyTags_leavesTheButtonsAboveTheKeyboard() {
        (10..40).forEach { fixture.tag(MediaKind.VIDEO, "tag $it") }
        val viewModel = fixture.manager()
        rule.setContent { ClipTheme(dynamicColor = false) { LabelManager(viewModel, onClose = {}) } }
        choose("tag 10", "다른 이름과 합치기")

        rule.showKeyboardUnderDialog(300.dp)

        listOf("합치기", "취소").forEach { rule.assertAboveKeyboard(rule.onNodeWithText(it).assertIsDisplayed(), 300.dp) }
    }

    @Test
    fun mergeOfAnImageTag_offersOnlyTagsOfTheSameGender() {
        fixture.tag(MediaKind.IMAGE, "Kim", gender = TagGender.FEMALE)
        fixture.tag(MediaKind.IMAGE, "Lee", gender = TagGender.FEMALE)
        fixture.tag(MediaKind.IMAGE, "Park", gender = TagGender.MALE)
        openManager()
        tab("이미지").performClick()

        choose("Kim", "다른 이름과 합치기")

        tab("Lee").assertExists()
        rule.onAllNodes(hasText("Park") and isSelectable()).assertCountEquals(0)
    }

    @Test
    fun delete_saysHowManyFilesLoseTheTagAndCancelKeepsIt() {
        fixture.tag(MediaKind.VIDEO, "Sea", FIRST, SECOND)
        openManager()

        choose("Sea", "삭제")
        rule.onNodeWithText("파일 2개에서 떨어집니다. 되돌릴 수 없습니다").assertIsDisplayed()
        rule.onNodeWithText("취소").performClick()
        rule.waitForIdle()
        assertEquals(listOf("Sea"), fixture.tagsOn(FIRST))

        choose("Sea", "삭제")
        rule.onNodeWithText("삭제").performClick()
        rule.waitForIdle()
        assertEquals(emptyList<String>(), fixture.tagsOn(FIRST))
        assertEquals(emptyList<String>(), fixture.tagNames(MediaKind.VIDEO))
    }

    private companion object {
        const val FIRST = "/movies/a.mp4"
        const val SECOND = "/movies/b.mp4"
        const val PHOTO = "/pictures/a.jpg"
    }
}
