package com.doggy.clip_manager.feature.audioplayer

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.media3.common.Player
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h740dp-160dpi")
class QueueSheetTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val one = audio("1.mp3")
    private val two = audio("2.mp3")
    private val three = audio("3.mp3")
    private val four = audio("4.mp3")
    private val queue = listOf(one, two, three, four)
    private val bed = AudioTestBed()
    private val player = testPlayer()
    private var playback = bed.playback(player)
    private lateinit var navigator: FakeNavigator

    @After
    fun end() = playback.close()

    private fun open(current: OpenRequest.File, queue: List<OpenRequest> = this.queue) {
        navigator = FakeNavigator(current, queue)
        val viewer = bed.viewer(playback)
        rule.setContent { PlayerHost(navigator, viewer, MiniPlayer(playback)) }
        rule.waitForIdle()
        openSheet()
    }

    private fun openSheet() {
        rule.onNodeWithContentDescription("재생 목록").performClick()
        rule.waitForIdle()
    }

    private fun row(track: OpenRequest.File): SemanticsNodeInteraction = rule.onNode(hasText(track.source.name) and hasSelection)

    private val hasSelection = SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)

    private fun remove(track: OpenRequest.File) {
        rule.onNodeWithContentDescription("${track.source.name} 재생 목록에서 빼기").performClick()
        rule.waitForIdle()
    }

    private fun handles() = rule.onAllNodesWithContentDescription("순서 바꾸기", substring = true, useUnmergedTree = true)

    private fun drag(track: OpenRequest.File, rows: Float, heldMs: Long = 0) {
        val rowHeight = row(track).fetchSemanticsNode().size.height
        val handle = rule.onNodeWithContentDescription("${track.source.name} 순서 바꾸기", useUnmergedTree = true)
        handle.performTouchInput {
            down(center)
            repeat(20) { moveBy(Offset(0f, rows * rowHeight / 20)) }
        }
        rule.mainClock.advanceTimeBy(heldMs)
        handle.performTouchInput { up() }
        rule.waitForIdle()
    }

    private fun shown(): List<String> = rule.onNodeWithTag(QUEUE_TAG).onChildren().fetchSemanticsNodes()
        .filter { SemanticsProperties.Selected in it.config }
        .sortedBy { it.positionInRoot.y }
        .map { node -> node.config[SemanticsProperties.Text].first { it.text.endsWith(".mp3") }.text }

    private fun loaded(): List<String> = rule.runOnIdle { List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId } }

    private fun names(vararg tracks: OpenRequest.File) = tracks.map { it.source.name }

    private fun ids(vararg tracks: OpenRequest.File) = tracks.map { it.mediaId }

    private fun skipToNext() {
        rule.runOnIdle { player.seekToNext() }
        rule.waitForIdle()
    }

    @Test
    fun theSheet_listsTheQueueAndMarksThePlayingTrack() {
        open(two)

        assertEquals(names(one, two, three, four), shown())
        row(two).assertIsSelected()
        rule.onNodeWithText("트랙 4개").assertExists()
    }

    @Test
    fun tappingATrack_playsItAndMovesTheNavigator() {
        open(one)
        rule.runOnIdle { player.pause() }

        row(three).performClick()
        rule.waitForIdle()

        assertEquals(three.mediaId, player.currentMediaItem?.mediaId)
        assertTrue(player.playWhenReady)
        assertEquals(three, navigator.current)
        row(three).assertIsSelected()
    }

    @Test
    fun draggingATrackDown_changesWhatPlaysNextAndStaysAfterTheNextTrack() {
        open(one)

        drag(two, rows = 1.2f)
        assertEquals(names(one, three, two, four), shown())
        skipToNext()

        assertEquals(three, navigator.current)
        assertEquals(ids(one, three, two, four), loaded())
        assertEquals(names(one, three, two, four), shown())
        assertEquals(two, navigator.adjacent(three, 1))
    }

    @Test
    fun draggingThePlayingTrackToTheEnd_keepsItPlaying() {
        open(one)
        rule.runOnIdle { player.playWhenReady = true }

        drag(one, rows = 9f)

        assertEquals(ids(two, three, four, one), loaded())
        assertEquals(one.mediaId, player.currentMediaItem?.mediaId)
        assertTrue(player.playWhenReady)
        assertEquals(one, navigator.current)
    }

    @Test
    fun draggingUpToTheTop_putsTheTrackFirst() {
        open(one)

        drag(four, rows = -9f)

        assertEquals(ids(four, one, two, three), loaded())
        assertEquals(names(four, one, two, three), shown())
    }

    @Test
    fun aScreenReader_movesATrackWithoutDragging() {
        open(one)
        val actions = row(two).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("위로 옮기기", "아래로 옮기기"), actions.map { it.label })

        rule.runOnIdle { actions.last().action() }
        rule.waitForIdle()

        assertEquals(ids(one, three, two, four), loaded())
        assertEquals(listOf("위로 옮기기"), row(four).fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label })
    }

    @Test
    fun removingAComingTrack_skipsItAndKeepsThePlayingOne() {
        open(one)

        remove(two)
        assertEquals(names(one, three, four), shown())
        assertEquals(one, navigator.current)
        skipToNext()

        assertEquals(three, navigator.current)
        assertEquals(ids(one, three, four), loaded())
    }

    @Test
    fun anEditedQueue_survivesTheMiniPlayer() {
        open(one)
        remove(two)
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)).performSemanticsAction(SemanticsActions.Dismiss)
        rule.waitForIdle()
        rule.onNodeWithContentDescription("최소화").performClick()
        rule.waitForIdle()

        rule.onNodeWithText("1.mp3").performClick()
        rule.waitForIdle()
        openSheet()

        assertEquals(names(one, three, four), shown())
        assertEquals(ids(one, three, four), loaded())
    }

    @Test
    fun removingThePlayingTrack_playsTheNextOne() {
        open(two)
        rule.runOnIdle { player.playWhenReady = true }

        remove(two)

        assertEquals(three.mediaId, player.currentMediaItem?.mediaId)
        assertTrue(player.playWhenReady)
        assertEquals(three, navigator.current)
        row(three).assertIsSelected()
        assertEquals(names(one, three, four), shown())
    }

    @Test
    fun removingThePausedTrack_staysPaused() {
        open(two)
        rule.runOnIdle { player.pause() }

        remove(two)

        assertEquals(three.mediaId, player.currentMediaItem?.mediaId)
        assertFalse(player.playWhenReady)
    }

    @Test
    fun removingThePlayingTrackWhileRepeatingOne_playsTheNextOneAndKeepsRepeating() {
        open(two)
        rule.runOnIdle { player.repeatMode = Player.REPEAT_MODE_ONE }

        remove(two)

        assertEquals(three.mediaId, player.currentMediaItem?.mediaId)
        assertEquals(Player.REPEAT_MODE_ONE, player.repeatMode)
    }

    @Test
    fun removingThePlayingTrackAtTheEnd_goesBackToTheFirstAndStops() {
        open(four)

        remove(four)

        assertEquals(one.mediaId, player.currentMediaItem?.mediaId)
        assertFalse(player.playWhenReady)
        assertEquals(one, navigator.current)
    }

    @Test
    fun removingThePlayingTrack_keepsItsPositionForLater() {
        bed.identified(two)
        val fake = FakePlayer()
        playback = bed.playback(fake)
        open(two)
        rule.runOnIdle { fake.reach(60_000) }

        remove(two)

        assertEquals(60_000L, runBlocking { bed.recents.latest(two.mediaId, null)?.lastPositionMs })
    }

    @Test
    fun aQueueOfOne_hasNoHandleAndRemovingItClosesThePlayer() {
        open(one, listOf(one))
        handles().assertCountEquals(0)

        remove(one)

        assertNull(playback.state.value)
        assertNull(navigator.openState.current)
        rule.onNodeWithContentDescription("닫기").assertDoesNotExist()
    }

    @Test
    fun removingTheLastTrackOfAWork_returnsToTheWork() {
        val zip = zipOf("work_queue.zip", "a.mp3" to "sound".toByteArray())
        val track = OpenRequest.File(FileOperationSource.Archived(zip, "a.mp3"))
        open(track, listOf(track, workOf(zip)))
        assertEquals(listOf("a.mp3"), shown())

        remove(track)

        assertNull(playback.state.value)
        assertEquals(workOf(zip), navigator.current)
    }

    @Test
    fun whileShuffled_theSheetShowsTheShuffledOrderWithoutHandles() {
        open(one)
        rule.runOnIdle { player.shuffleModeEnabled = true }
        rule.waitForIdle()

        val order = shown()
        handles().assertCountEquals(0)
        val played = listOf(navigator.current) + List(3) { skipToNext().let { navigator.current } }

        assertEquals(played.map { (it as OpenRequest.File).source.name }, order)
        assertNotEquals(names(one, two, three, four), order)
    }

    @Test
    fun whileShuffled_tappingAndRemovingKeepTheShownOrder() {
        open(one)
        rule.runOnIdle { player.shuffleModeEnabled = true }
        rule.waitForIdle()
        val order = shown().map { name -> queue.first { it.source.name == name } }

        row(order[2]).performClick()
        rule.waitForIdle()
        assertEquals(order.map { it.source.name }, shown())
        remove(order[2])

        assertEquals((order - order[2]).map { it.source.name }, shown())
        assertEquals(order[3], navigator.current)
    }

    @Test
    fun aTrackThatCannotBeRead_staysMarkedAndCanBeRemoved() {
        open(one)
        rule.waitRunningMain(5_000) { playback.state.value?.playback == PlaybackState.Error }
        rule.waitForIdle()

        row(four).performClick()
        rule.waitForIdle()
        rule.onNode(hasText("1.mp3") and hasText("파일을 열 수 없습니다")).assertExists()
        remove(one)

        assertEquals(names(two, three, four), shown())
    }

    @Test
    fun removingTheUnreadablePlayingTrack_opensTheNextOne() {
        open(one)
        rule.waitRunningMain(5_000) { playback.state.value?.playback == PlaybackState.Error }

        rule.runOnIdle { playback.remove(one) }

        assertEquals(two.mediaId, player.currentMediaItem?.mediaId)
        assertNull(player.playerError)
        assertTrue(player.playWhenReady)
    }

    @Test
    fun aQueueOfFiveThousand_opensAtThePlayingTrackAndStaysEditable() {
        val many = List(5_000) { audio("$it.mp3") }
        open(many[3_000], many)

        row(many[3_000]).assertIsDisplayed().assertIsSelected()
        remove(many[3_001])
        drag(many[3_000], rows = 1.2f)
        rule.onNodeWithTag(QUEUE_TAG).performScrollToNode(hasContentDescription("4999.mp3", substring = true))

        assertEquals(ids(many[3_002], many[3_000], many[3_003]), loaded().subList(3_000, 3_003))
        assertEquals(many[3_000], navigator.current)
    }

    @Test
    fun holdingARowAtTheEdge_scrollsTheListUnderIt() {
        val many = List(60) { audio("$it.mp3") }
        open(many[0], many)

        drag(many[2], rows = 30f, heldMs = 1_000)

        val place = loaded().indexOf(many[2].mediaId)
        assertTrue("moved to $place", place > 12)
        assertEquals(loaded(), navigator.audioQueue(many[0]).map { it.mediaId })
    }
}
