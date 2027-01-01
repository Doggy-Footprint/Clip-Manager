package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import com.doggy.clip_manager.core.extension.ClipRange
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.RecentPlayback
import com.doggy.clip_manager.feature.videoplayer.engine.SeekMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
class PlayerMergedGroupTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val fixture = PlayerFixture()
    private val player by lazy { ShownPlayer(rule, fixture) }
    private lateinit var first: File
    private lateinit var second: File
    private lateinit var third: File
    private lateinit var alone: File

    @Before
    fun prepareThreePartsAndAnotherVideo() {
        ShadowTrackPlayer.reset()
        ShadowTrackPlayer.positionMs = 0
        first = video("part1.mp4", 20_000)
        second = video("part2.mp4", 10_000)
        third = video("part3.mp4", 30_000)
        alone = video("alone.mp4", 40_000)
    }

    private fun video(name: String, durationMs: Long): File {
        ShadowTrackPlayer.durationsMs[name] = durationMs
        return temp.newFile(name)
    }

    private fun merge(vararg videos: File): Long = runBlocking { fixture.merge(*videos) }

    private fun showGroup(vararg queue: File) {
        merge(first, second, third)
        player.show(first, *queue)
        player.await { player.lengthMs == 60_000L }
    }

    private fun lastSeek() = ShadowTrackPlayer.seeks.last()

    private fun saved(video: File): RecentPlayback? = runBlocking { fixture.recents.latest(video.path, fixture.fingerprintOf(video)) }

    @Test
    fun aGroup_hasOneSeekBarOverTheWholeLength_andSaysWhichPartPlays() {
        showGroup()

        assertTrue(player.shows("1/3"))
        assertTrue(player.shows("part1.mp4"))
        assertEquals(0L, player.positionMs)
    }

    @Test
    fun aGroup_isMeasuredWithoutStartingAPlayerForEveryPart() {
        showGroup()

        assertEquals(0, ShadowTrackPlayer.calls.count { it == "open part3.mp4" })
    }

    @Test
    fun whenAPartEnds_theNextPartPlaysByItself_andTheSeekBarGoesOn() {
        showGroup()

        player.playToTheEnd()
        player.awaitPlaying(second)

        ShadowTrackPlayer.positionMs = 1_000
        player.await { player.positionMs == 21_000L }
        assertTrue(player.shows("2/3"))
        assertTrue(player.shows("part2.mp4"))
        rule.onNode(desc(Desc.PLAY)).assertDoesNotExist()
    }

    @Test
    fun seekingIntoAnotherPart_playsThatPartFromTheRightPlace_inBothDirections() {
        showGroup()

        player.seekTo(35_000)
        player.awaitPlaying(third)
        assertEquals(5_000L to SeekMode.EXACT.nativeValue, lastSeek())
        assertEquals(35_000L, player.positionMs)

        player.seekTo(12_000)
        player.awaitPlaying(first)
        assertEquals(12_000L to SeekMode.EXACT.nativeValue, lastSeek())
    }

    @Test
    fun seekingWhilePaused_showsTheOtherPartAndStaysPaused() {
        showGroup()
        player.tap(Desc.PAUSE)

        player.seekTo(20_000)
        player.await { player.shownName == second.name }

        assertEquals(second.name, ShadowTrackPlayer.playingFile)
        assertEquals(0L to SeekMode.EXACT.nativeValue, lastSeek())
        assertFalse(ShadowTrackPlayer.playing)
    }

    @Test
    fun skippingBackNearTheStartOfAPart_goesIntoThePartBefore() {
        showGroup()
        player.seekTo(22_000)
        player.awaitPlaying(second)

        player.tap(Desc.REWIND)
        player.awaitPlaying(first)

        assertEquals(17_000L to SeekMode.EXACT.nativeValue, lastSeek())
    }

    @Test
    fun theEndOfTheLastPart_stopsTheGroup_andPlayingAgainStartsFromTheFirstPart() {
        showGroup()
        player.seekTo(59_000)
        player.awaitPlaying(third)

        player.playToTheEnd()
        player.await { !ShadowTrackPlayer.playing }
        player.tap(Desc.PLAY)

        player.awaitPlaying(first)
        assertEquals(0L, player.positionMs)
    }

    @Test
    fun repeatingOneItem_repeatsTheWholeGroup() {
        runBlocking { fixture.settings.update { copy(repeat = RepeatMode.ONE) } }
        showGroup(first, alone)
        player.seekTo(59_000)
        player.awaitPlaying(third)

        player.playToTheEnd()

        player.awaitPlaying(first)
    }

    @Test
    fun aGroup_countsAsOneItemOfTheQueue() {
        showGroup(first, alone, second, third)

        player.tap(Desc.NEXT)
        player.awaitPlaying(alone)
        rule.onNode(desc(Desc.NEXT)).assertExists()
        player.tap(Desc.PREVIOUS)

        player.await { player.shownName in setOf(first.name, second.name, third.name) && player.lengthMs == 60_000L }
        assertEquals(
            listOf(first, second, third, alone).map { OpenRequest.Video(it.path) },
            player.navigator.openState.videoSlot?.queue,
        )
    }

    @Test
    fun afterTheLastPart_theQueueGoesOnWithTheVideoAfterTheGroup() {
        showGroup(first, alone)
        player.seekTo(59_000)
        player.awaitPlaying(third)

        player.playToTheEnd()

        player.awaitPlaying(alone)
    }

    @Test
    fun aBookmarkAddedInALaterPart_belongsToThatFile() {
        showGroup()
        player.seekTo(26_000)
        player.awaitPlaying(second)

        player.tap(Desc.BOOKMARK)
        rule.waitForIdle()

        val bookmarks = runBlocking { fixture.metadata.observeAllBookmarks().first() }
        assertEquals(listOf(fixture.fingerprintOf(second) to 6_000L), bookmarks.map { it.fingerprint to it.position })
    }

    @Test
    fun leavingAPart_savesItsOwnPosition() {
        showGroup()
        player.seekTo(26_000)
        player.awaitPlaying(second)
        ShadowTrackPlayer.positionMs = 7_000

        player.navigator.closeVideo()
        rule.waitForIdle()

        assertEquals(7_000L, saved(second)?.lastPositionMs)
        assertNull(saved(third))
    }

    @Test
    fun openingAGroupAgain_continuesInThePartThatWasPlaying() {
        merge(first, second, third)
        runBlocking {
            fixture.recents.record(RecentPlayback(first.path, 20_000, playedAtMs = 1, fixture.fingerprintOf(first)))
            fixture.recents.record(RecentPlayback(second.path, 7_000, playedAtMs = 2, fixture.fingerprintOf(second)))
        }

        player.show(first, plays = second)

        assertEquals(7_000L to SeekMode.EXACT.nativeValue, lastSeek())
    }

    @Test
    fun openingALaterPartOnItsOwn_startsThere() {
        merge(first, second, third)

        player.show(second)
        player.await { player.lengthMs == 60_000L }

        assertEquals(20_000L, player.positionMs)
        assertTrue(player.shows("2/3"))
    }

    @Test
    fun aPartThatCannotBePlayed_isSkipped() {
        ShadowTrackPlayer.unreadable += second.name
        merge(first, second, third)
        player.show(first)
        player.await { player.lengthMs == 50_000L }

        player.playToTheEnd()

        player.awaitPlaying(third)
    }

    @Test
    fun aPartThatIsGoneFromTheDisk_isLeftOut() {
        second.delete()
        merge(first, second, third)

        player.show(first)

        player.await { player.lengthMs == 50_000L }
        assertTrue(player.shows("1/2"))
    }

    @Test
    fun groupingTheVideoWhileItPlays_addsTheOtherParts_withoutStartingOver() {
        fixture.identify(first)
        player.show(first)
        ShadowTrackPlayer.positionMs = 9_000
        ShadowTrackPlayer.seeks.clear()

        val group = merge(first, second)
        player.await { player.lengthMs == 30_000L }

        assertTrue(ShadowTrackPlayer.playing)
        assertTrue(ShadowTrackPlayer.seeks.isEmpty())
        player.await { player.positionMs == 9_000L }

        runBlocking { fixture.groups.dissolve(group) }
        player.await { player.lengthMs == 20_000L }
        assertTrue(ShadowTrackPlayer.playing)
    }

    @Test
    fun aRepeatedRangeOverABoundary_loopsAcrossTheFiles_andTheEditorGetsThePartOfTheShownFile() {
        showGroup()
        player.seekTo(18_000)
        player.chooseInMenu("구간 반복")
        player.press("A 시작점")
        player.seekTo(24_000)
        player.awaitPlaying(second)
        player.press("B 끝점")

        player.tap(Desc.EDIT)
        assertEquals(EditStart(second.path, 10_000_000, ClipRange(0, 4_000_000)), player.edits.last())

        ShadowTrackPlayer.positionMs = 4_100
        player.awaitPlaying(first)
        assertEquals(18_000L to SeekMode.EXACT.nativeValue, lastSeek())
    }

    @Test
    fun soundGroups_doNotTouchVideos() {
        listOf(first, second).forEach(fixture::identify)
        runBlocking { fixture.groups.setGroup(MediaKind.AUDIO, listOf(first, second).map(fixture::fingerprintOf)) }

        player.show(first)
        rule.waitForIdle()

        assertEquals(20_000L, player.lengthMs)
    }
}
