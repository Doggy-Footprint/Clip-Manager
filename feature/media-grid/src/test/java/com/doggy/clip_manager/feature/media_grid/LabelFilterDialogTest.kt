package com.doggy.clip_manager.feature.media_grid

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.testing.compose.assertAboveKeyboard
import com.doggy.clip_manager.core.testing.compose.showKeyboardUnderDialog
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LabelFilterDialogTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private var filter by mutableStateOf(GridFilter())

    private var choices = LabelChoices(
        tags = listOf(LabelChoice(1, "여행_2024", 12, starred = true), LabelChoice(2, "바다", 3), LabelChoice(3, "안 쓰는 태그", 0)),
        actors = listOf(LabelChoice(1, "이서준", 7)),
    )

    private fun open(kind: MediaKind) = composeTestRule.setContent {
        LabelFilterDialog(kind, filter, choices, onFilter = { filter = it(filter) }, onDismiss = {})
    }

    private fun label(name: String): SemanticsNodeInteraction {
        val row = hasText(name) and hasClickAction() and hasStateDescription(ruleShownFor(name))
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(row)
        return composeTestRule.onNode(row).assertHeightIsAtLeast(48.dp)
    }

    private fun ruleShownFor(name: String): String {
        val rule = choices.tags.firstOrNull { it.name == name }?.let { filter.tagRules[it.id] } ?: choices.actors.firstOrNull { it.name == name }?.let { filter.actorRules[it.id] }
        return when (rule) {
            null -> ""
            LabelRule.INCLUDE -> "포함"
            LabelRule.ANY_OF -> "OR"
            LabelRule.EXCLUDE -> "제외"
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun manyLabels_leaveTheButtonsAboveTheKeyboard() {
        choices = choices.copy(tags = (1L..40L).map { LabelChoice(it, "tag $it", 1) })
        open(MediaKind.VIDEO)

        composeTestRule.showKeyboardUnderDialog(300.dp)

        listOf("닫기", "모두 해제").forEach { composeTestRule.assertAboveKeyboard(composeTestRule.onNodeWithText(it).assertIsDisplayed(), 300.dp) }
    }

    @Test
    fun tapIncludesAndLongPressExcludes_forVideoTagsAndActors() {
        open(MediaKind.VIDEO)

        label("바다").performClick()
        assertEquals(mapOf(2L to LabelRule.INCLUDE), filter.tagRules)
        label("바다").performTouchInput { longClick() }
        assertEquals(mapOf(2L to LabelRule.EXCLUDE), filter.tagRules)
        label("바다").performTouchInput { longClick() }
        assertEquals(emptyMap<Long, LabelRule>(), filter.tagRules)
        label("이서준").performClick()
        assertEquals(mapOf(1L to LabelRule.INCLUDE), filter.actorRules)
        label("이서준").performTouchInput { longClick() }
        assertEquals(GridFilter(actorRules = mapOf(1L to LabelRule.EXCLUDE)), filter)
        composeTestRule.onAllNodesWithText("OR").assertCountEquals(0)
    }

    @Test
    fun watchStates_canBeCombined_andAreOfferedForVideosOnly() {
        open(MediaKind.VIDEO)

        composeTestRule.onNodeWithText("안 본 영상").performClick()
        composeTestRule.onNodeWithText("보던 영상").performClick()
        assertEquals(setOf(WatchState.UNWATCHED, WatchState.STARTED), filter.watchStates)
        composeTestRule.onNodeWithText("안 본 영상").performClick()
        assertEquals(setOf(WatchState.STARTED), filter.watchStates)
        composeTestRule.onNodeWithText("모두 해제").performClick()

        assertEquals(GridFilter(), filter)
    }

    @Test
    fun watchStates_areNotOfferedForAudio() {
        open(MediaKind.AUDIO)

        composeTestRule.onAllNodesWithText("안 본 영상").assertCountEquals(0)
    }

    @Test
    fun imageTags_followTheRuleChosenForTapping() {
        open(MediaKind.IMAGE)

        label("여행_2024").performClick()
        composeTestRule.onNodeWithText("OR").performClick()
        label("바다").performClick()

        assertEquals(mapOf(1L to LabelRule.INCLUDE, 2L to LabelRule.ANY_OF), filter.tagRules)
        val excluding = hasText("제외") and hasClickAction()
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(excluding)
        composeTestRule.onNode(excluding).performClick()
        label("바다").performClick()
        assertEquals(LabelRule.EXCLUDE, filter.tagRules[2])
        label("이서준").performClick()
        assertEquals(mapOf(1L to LabelRule.INCLUDE), filter.actorRules)
    }

    @Test
    fun labelsWithoutAFile_areLeftOutUnlessTheyAreInUse() {
        filter = GridFilter(tagRules = mapOf(3L to LabelRule.EXCLUDE))
        open(MediaKind.VIDEO)
        label("안 쓰는 태그").performTouchInput { longClick() }

        composeTestRule.onAllNodesWithText("안 쓰는 태그").assertCountEquals(0)
    }

    @Test
    fun find_ignoresCaseAndUnderscores() {
        open(MediaKind.VIDEO)

        composeTestRule.onNodeWithTag(LABEL_FIND_FIELD_TAG).performTextInput("행 20")

        label("여행_2024").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("바다").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("배우").assertCountEquals(0)
        composeTestRule.onNodeWithTag(LABEL_FIND_FIELD_TAG).performTextInput("없는 이름")
        composeTestRule.onNodeWithText("보여 줄 태그나 배우가 없습니다").assertIsDisplayed()
    }

    @Test
    fun clear_removesEveryRule() {
        open(MediaKind.VIDEO)
        composeTestRule.onNodeWithText("모두 해제").assertIsNotEnabled()

        composeTestRule.onNodeWithText("태그 없는 파일만").performClick()
        assertEquals(GridFilter(untaggedOnly = true), filter)
        composeTestRule.onNodeWithText("모두 해제").assertIsEnabled().performClick()

        assertEquals(GridFilter(), filter)
    }

    @Test
    fun bar_namesEachRuleAndDropsTheOneTapped() {
        filter = GridFilter(tagRules = mapOf(1L to LabelRule.INCLUDE, 2L to LabelRule.ANY_OF), actorRules = mapOf(1L to LabelRule.EXCLUDE), watchStates = setOf(WatchState.FINISHED))
        composeTestRule.setContent { Column { FilterBar(filter, choices, compact = false, onFilter = { filter = it(filter) }) } }

        composeTestRule.onNodeWithText("다 본 영상").performClick()
        assertEquals(emptySet<WatchState>(), filter.watchStates)
        composeTestRule.onNodeWithText("포함 여행_2024").assertIsDisplayed()
        composeTestRule.onNodeWithText("OR 바다").assertIsDisplayed().performClick()
        assertEquals(mapOf(1L to LabelRule.INCLUDE), filter.tagRules)
        composeTestRule.onNodeWithText("제외 이서준").performClick()
        assertEquals(emptyMap<Long, LabelRule>(), filter.actorRules)
        composeTestRule.onNodeWithText("모두 해제").performClick()
        assertEquals(GridFilter(), filter)
    }
}
