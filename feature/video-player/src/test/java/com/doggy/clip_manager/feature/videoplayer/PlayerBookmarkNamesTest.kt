package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.isEnabled
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.feature.videoplayer.engine.SeekMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi", shadows = [ShadowTrackPlayer::class])
class PlayerBookmarkNamesTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val player by lazy { ShownPlayer(rule) }
    private val fixture get() = player.fixture
    private lateinit var clip: File

    @Before
    fun prepareVideo() {
        ShadowTrackPlayer.reset()
        ShadowTrackPlayer.durationMs = 60_000
        clip = temp.newFile("clip.mp4")
        fixture.identify(clip)
    }

    private fun stored(): List<Pair<Long, String?>> = runBlocking {
        fixture.metadata.observeBookmarks(fixture.fingerprintOf(clip)).first().map { it.position to it.name }
    }

    private fun bookmarkAt(positionMs: Long, name: String = "") = runBlocking {
        val id = fixture.metadata.addBookmark(fixture.fingerprintOf(clip), MediaKind.VIDEO, positionMs)
        fixture.fileInfo.renameBookmark(id, name)
    }

    private fun openList() {
        player.await { rule.onAllNodes(desc(Desc.BOOKMARK) and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(desc(Desc.BOOKMARK)).performTouchInput { longClick() }
        rule.waitForIdle()
    }

    @Test
    fun aNoteWrittenWhileTheVideoPlays_marksTheMomentTheWritingStarted() {
        player.show(clip)
        ShadowTrackPlayer.positionMs = 12_000
        openList()
        player.await { player.shows("0:12에 추가") }

        rule.onNodeWithTag("bookmarkNote").performTextInput("후렴")
        ShadowTrackPlayer.positionMs = 19_000
        player.await { player.positionMs == 19_000L }
        player.press("0:12에 추가")

        assertEquals(listOf(12_000L to "후렴"), stored())
        player.await { player.shows("후렴") && player.shows("0:19에 추가") }
    }

    @Test
    fun aBookmarkAddedWithoutANote_isCalledByItsTime() {
        player.show(clip)
        ShadowTrackPlayer.positionMs = 12_000
        openList()
        player.await { player.shows("0:12에 추가") }

        player.press("0:12에 추가")

        assertEquals(listOf(12_000L to null), stored())
        player.await { player.shows("0:12") }
    }

    @Test
    fun aBookmarkCanBeRenamedLater_andAnEmptyNameBringsTheTimeBack() {
        bookmarkAt(30_000, "예전 이름")
        player.show(clip)
        openList()

        player.tap("북마크 이름 바꾸기")
        rule.onNodeWithTag("nameField").performTextReplacement("새 이름")
        player.press("확인")
        player.await { player.shows("새 이름") }
        assertEquals(listOf(30_000L to "새 이름"), stored())

        player.tap("북마크 이름 바꾸기")
        rule.onNodeWithTag("nameField").performTextReplacement(" ")
        player.press("확인")
        player.await { !player.shows("새 이름") && player.shows("0:30") }
        assertEquals(listOf(30_000L to null), stored())
    }

    @Test
    fun droppingTheSeekBarNextToABookmark_landsOnIt_butFartherAwayDoesNot() {
        bookmarkAt(30_000)
        player.show(clip)
        rule.waitForIdle()

        rule.onNode(seekBar).performSemanticsAction(SemanticsActions.SetProgress) { it(30_300f) }
        assertEquals(30_000L to SeekMode.EXACT.nativeValue, ShadowTrackPlayer.seeks.last())

        rule.onNode(seekBar).performSemanticsAction(SemanticsActions.SetProgress) { it(32_000f) }
        assertEquals(32_000L to SeekMode.EXACT.nativeValue, ShadowTrackPlayer.seeks.last())
    }

    @Test
    fun tappingANamedBookmark_seeksToIt() {
        bookmarkAt(30_000, "후렴")
        player.show(clip)
        openList()

        rule.onNodeWithText("후렴").performClick()

        player.await { ShadowTrackPlayer.seeks.lastOrNull() == 30_000L to SeekMode.EXACT.nativeValue }
    }
}
