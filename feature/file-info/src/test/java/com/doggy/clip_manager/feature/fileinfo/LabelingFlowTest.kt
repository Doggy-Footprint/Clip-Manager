package com.doggy.clip_manager.feature.fileinfo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.testing.compose.assertAboveKeyboard
import com.doggy.clip_manager.core.testing.compose.showKeyboardUnderDialog
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Collections

private const val TIMEOUT_MS = 5_000L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LabelingFlowTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val fixture = FileInfoFixture()
    private val messages = mutableListOf<String>()

    private fun file(path: String, readable: Boolean = true): File {
        val file = File(folder.root, path)
        file.parentFile?.mkdirs()
        file.createNewFile()
        if (readable) fixture.readable(file.path)
        return file
    }

    private fun start(purpose: LabelingPurpose, vararg selected: File, more: List<FileOperationSource> = emptyList()) =
        start(fixture.labeling(), purpose, *selected, more = more)

    private fun start(viewModel: LabelingViewModel, purpose: LabelingPurpose, vararg selected: File, more: List<FileOperationSource> = emptyList()) {
        rule.setContent { ClipTheme(dynamicColor = false) { LabelingFlow(viewModel) { messages += it } } }
        rule.runOnUiThread { viewModel.start(purpose, selected.map { FileOperationSource.Local(it) } + more) }
    }

    private fun shows(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(text: String) = rule.waitRunningMain(TIMEOUT_MS) { shows(text) }

    private fun type(name: String, hint: String = "태그 입력") = rule.onNode(hasSetTextAction() and hasText(hint)).performTextInput(name)

    private fun apply() {
        rule.onNodeWithText("적용").assertIsEnabled().performClick()
        rule.waitRunningMain(TIMEOUT_MS) { messages.isNotEmpty() }
    }

    @Test
    fun selectionOfTwoKinds_asksForTheKindAndTagsOnlyFilesOfIt() {
        val video = file("a.mp4")
        val images = listOf(file("a.jpg"), file("b.PNG"))
        start(LabelingPurpose.TAGS, video, *images.toTypedArray())
        waitFor("어떤 파일에 붙일까요?")
        rule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        rule.onNodeWithText("동영상 1개").assertIsDisplayed()

        rule.onNodeWithText("이미지 2개").performClick()
        rule.onNodeWithText("이미지 2개에 적용합니다").assertIsDisplayed()
        rule.onNodeWithText("적용").assertIsNotEnabled()
        type("Sea")
        rule.onNodeWithContentDescription("추가").performClick()
        apply()

        images.forEach { assertEquals(listOf("Sea"), fixture.tagsOn(it.path)) }
        assertEquals(emptyList<String>(), fixture.tagsOn(video.path))
        assertEquals(listOf("이미지 2개에 태그를 붙였습니다"), messages)
        assertEquals(false, shows("태그 붙이기"))
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun manyChosenTags_leaveTheButtonsAboveTheKeyboard() {
        val viewModel = fixture.labeling()
        start(viewModel, LabelingPurpose.TAGS, file("a.mp4"))
        waitFor("동영상 1개에 적용합니다")
        rule.runOnUiThread { (1..30).mapNotNull { Label.parse("a longer tag $it") }.forEach(viewModel::add) }

        rule.showKeyboardUnderDialog(300.dp)

        listOf("적용", "취소").forEach { rule.assertAboveKeyboard(rule.onNodeWithText(it).assertIsDisplayed(), 300.dp) }
    }

    @Test
    fun selectionOfOneKind_showsTheCountWithoutAskingAndAppliesATypedName() {
        val songs = listOf(file("a.mp3"), file("b.flac"))
        start(LabelingPurpose.TAGS, *songs.toTypedArray())
        waitFor("음성 2개에 적용합니다")
        assertEquals(false, shows("어떤 파일에 붙일까요?"))

        type("Live")
        apply()

        songs.forEach { assertEquals(listOf("Live"), fixture.tagsOn(it.path)) }
        assertEquals(listOf("Live"), fixture.tagNames(MediaKind.AUDIO))
    }

    @Test
    fun folder_isWalkedToTheBottomWithoutHiddenFiles() {
        val album = folder.newFolder("album")
        val found = listOf(file("album/one.mp4"), file("album/deep/er/two.mkv"))
        val hidden = listOf(file("album/.thumbs/three.mp4"), file("album/.four.mp4"))
        file("album/note.txt")
        file("album/deep/photo.jpg")
        start(LabelingPurpose.TAGS, album, found.first())
        waitFor("동영상 2개")

        rule.onNodeWithText("동영상 2개").performClick()
        waitFor("동영상 2개에 적용합니다")
        rule.onNodeWithText("이미지 1개").assertIsDisplayed()
        type("Trip")
        rule.waitRunningMain(TIMEOUT_MS) { !shows("폴더에서 찾는 중…") }
        apply()

        found.forEach { assertEquals(listOf("Trip"), fixture.tagsOn(it.path)) }
        hidden.forEach { assertEquals(emptyList<String>(), fixture.tagsOn(it.path)) }
    }

    @Test
    fun cancelDuringALongWalk_stopsReadingFoldersAndClosesTheDialog() {
        val listed = Collections.synchronizedList(mutableListOf<String>())
        val stopped = Collections.synchronizedList(mutableListOf<String>())
        val album = folder.newFolder("album")
        file("album/one.mp4")
        folder.newFolder("album", "slow")
        folder.newFolder("album", "slow", "never")
        val files = DiskFiles { dir ->
            listed += dir.name
            if (dir.name == "slow") {
                try {
                    awaitCancellation()
                } catch (e: CancellationException) {
                    stopped += dir.name
                    throw e
                }
            }
        }
        start(fixture.labeling(files), LabelingPurpose.TAGS, album)
        rule.waitRunningMain(TIMEOUT_MS) { "slow" in listed }
        waitFor("동영상 1개")
        rule.onNodeWithText("폴더에서 찾는 중…").assertIsDisplayed()
        rule.onNodeWithText("동영상 1개").performClick()
        type("Trip")
        rule.onNodeWithText("적용").assertIsNotEnabled()

        rule.onNodeWithText("취소").performClick()
        rule.waitRunningMain(TIMEOUT_MS) { stopped.isNotEmpty() }

        assertEquals(false, shows("태그 붙이기"))
        assertEquals(listOf("album", "slow"), listed)
        assertEquals(emptyList<String>(), messages)
        assertEquals(emptyList<String>(), fixture.tagNames(MediaKind.VIDEO))
    }

    @Test
    fun filesWithoutAPath_areCountedBeforeAndAfterApplying() {
        val video = file("a.mp4")
        start(LabelingPurpose.TAGS, video, more = listOf(FileOperationSource.Content("content://media/1", "b.mp4")))
        waitFor("동영상 1개에 적용합니다")
        rule.onNodeWithText("경로가 없는 파일 1개는 뺍니다").assertIsDisplayed()

        type("Sea")
        apply()

        assertEquals(listOf("동영상 1개에 태그를 붙였습니다. 경로가 없는 파일 1개는 뺐습니다"), messages)
    }

    @Test
    fun fileThatCannotBeRead_isLeftOutOfTheResult() {
        start(LabelingPurpose.TAGS, file("a.mp4"), file("broken.mp4", readable = false))
        waitFor("동영상 2개에 적용합니다")

        type("Sea")
        apply()

        assertEquals(listOf("동영상 1개에 태그를 붙였습니다. 읽지 못한 파일 1개는 뺐습니다"), messages)
    }

    @Test
    fun actors_areGivenToTheSelectedVideosOnly() {
        val video = file("a.mp4")
        val image = file("a.jpg")
        fixture.actor("Kim")
        start(LabelingPurpose.ACTORS, video, image)
        waitFor("동영상 1개에 적용합니다")
        assertEquals(false, shows("어떤 파일에 붙일까요?"))

        rule.waitRunningMain(TIMEOUT_MS) { shows("Kim") }
        rule.onNodeWithText("Kim").performClick()
        type("Lee", hint = "배우 이름 입력")
        apply()

        assertEquals(listOf("Kim", "Lee"), fixture.actorsOn(video.path))
        assertEquals(emptyList<String>(), fixture.actorsOn(image.path))
        assertEquals(listOf("동영상 1개에 배우를 지정했습니다"), messages)
    }

    @Test
    fun cancelWhileFilesAreRead_tagsNothing() {
        val first = file("a.mp4")
        val stuck = file("b.mp4")
        val identities = object : MediaIdentityRepository by fixture.identities {
            override suspend fun resolve(path: String): String? = if (path == stuck.path) awaitCancellation() else fixture.identities.resolve(path)
        }
        start(fixture.labeling(identities = identities), LabelingPurpose.TAGS, first, stuck)
        waitFor("동영상 2개에 적용합니다")
        type("Sea")
        rule.onNodeWithText("적용").performClick()
        rule.mainClock.advanceTimeBy(1_000)
        waitFor("파일 읽는 중 1 / 2")

        rule.onNodeWithText("취소").performClick()
        rule.waitForIdle()

        assertTrue(messages.isEmpty())
        assertEquals(false, shows("파일 읽는 중 1 / 2"))
        assertEquals(emptyList<String>(), fixture.tagsOn(first.path))
        assertEquals(emptyList<String>(), fixture.tagNames(MediaKind.VIDEO))
    }
}
