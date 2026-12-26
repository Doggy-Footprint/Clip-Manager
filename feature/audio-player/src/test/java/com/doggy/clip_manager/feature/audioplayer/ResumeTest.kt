package com.doggy.clip_manager.feature.audioplayer

import androidx.media3.common.C
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.RecentPlayback
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

private const val LENGTH_MS = 185_000L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ResumeTest {
    private val bed = AudioTestBed()
    private val lesson = audio("lesson.mp3")
    private val next = audio("next.mp3")
    private val opened = mutableListOf<AudioPlayback>()
    private lateinit var player: FakePlayer

    @After
    fun end() = opened.forEach(AudioPlayback::close)

    private fun open(
        request: OpenRequest.File,
        queue: List<OpenRequest.File> = listOf(request),
        saved: ResumePoint? = null,
        bed: AudioTestBed = this.bed,
        lengthMs: Long = LENGTH_MS,
    ): AudioPlayback {
        player = FakePlayer(lengthMs)
        return bed.playback(player).also {
            opened += it
            it.show(queue, request, saved)
            settle()
        }
    }

    private fun settle() = ShadowLooper.idleMainLooper()

    private fun leaveAt(playback: AudioPlayback, positionMs: Long) {
        player.reach(positionMs)
        playback.close()
        settle()
    }

    private fun savedPosition(request: OpenRequest.File): Long? = runBlocking {
        val path = (request.source as FileOperationSource.Local).file.path
        bed.recents.latest(path, bed.identities.resolve(path))?.lastPositionMs
    }

    @Test
    fun openedAgain_continuesWhereItWasLeft() {
        leaveAt(open(lesson), 60_000)

        open(lesson)

        assertEquals(60_000L, player.currentPosition)
        assertTrue(player.isPlaying)
    }

    @Test
    fun leftWithinThreeSecondsOfTheEnd_startsOver() {
        leaveAt(open(lesson), LENGTH_MS - 3_000)

        open(lesson)

        assertEquals(0L, player.currentPosition)
    }

    @Test
    fun leftJustBeforeTheLastThreeSeconds_stillContinues() {
        leaveAt(open(lesson), LENGTH_MS - 3_001)

        open(lesson)

        assertEquals(LENGTH_MS - 3_001, player.currentPosition)
    }

    @Test
    fun playedToTheEnd_startsOver() {
        val playback = open(lesson)
        player.finishTrack()
        playback.close()
        settle()

        open(lesson)

        assertEquals(0L, player.currentPosition)
    }

    @Test
    fun theSameContentAtAnotherPath_continues() {
        val moved = audio("moved/lesson.mp3")
        bed.identified(lesson, "content")
        bed.identified(moved, "content")
        leaveAt(open(lesson), 60_000)

        open(moved)

        assertEquals(60_000L, player.currentPosition)
    }

    @Test
    fun aTrackInsideAnArchive_continuesEvenFromACopyOfTheArchive() {
        val sound = "sound".toByteArray()
        val album = zipOf("album.zip", "disc/track.mp3" to sound)
        val copy = zipOf("copy.zip", "track.mp3" to sound)
        val track = OpenRequest.File(FileOperationSource.Archived(album, "disc/track.mp3"))
        val playback = open(track)
        awaitUntil { playback.state.value?.fingerprint != null }
        leaveAt(playback, 60_000)

        val again = open(OpenRequest.File(FileOperationSource.Archived(copy, "track.mp3")))
        awaitUntil { again.state.value?.fingerprint != null }

        assertEquals(60_000L, player.currentPosition)
    }

    @Test
    fun aMissingArchive_stillPlaysWithoutAPosition() {
        val track = OpenRequest.File(FileOperationSource.Archived(File(appContext.cacheDir, "gone.zip"), "track.mp3"))

        val playback = open(track)
        awaitUntil { player.isPlaying }

        assertNull(playback.state.value?.fingerprint)
    }

    @Test
    fun theNextFile_continuesFromItsOwnPosition() {
        leaveAt(open(next), 40_000)
        val playback = open(lesson, listOf(lesson, next))
        player.reach(20_000)

        playback.next()
        settle()

        assertEquals(40_000L, player.currentPosition)
        assertEquals(20_000L, savedPosition(lesson))
    }

    @Test
    fun runningIntoTheNextFile_continuesFromItsOwnPositionAndFinishesThePrevious() {
        leaveAt(open(next), 40_000)
        val playback = open(lesson, listOf(lesson, next))

        player.finishTrack()
        settle()

        assertEquals(next, playback.state.value?.current)
        assertEquals(40_000L, player.currentPosition)
        assertEquals(0L, savedPosition(lesson))
    }

    @Test
    fun pausing_savesThePosition() {
        val playback = open(lesson)
        player.reach(60_000)

        playback.toggle()
        settle()

        assertEquals(60_000L, savedPosition(lesson))
    }

    @Test
    fun playingOn_savesThePositionNowAndThen() {
        open(lesson)
        player.reach(60_000)

        ShadowLooper.idleMainLooper(SAVE_EVERY_MS, TimeUnit.MILLISECONDS)

        assertEquals(60_000L, savedPosition(lesson))
    }

    @Test
    fun aFileWhoseLengthIsUnknown_keepsTheSavedPosition() {
        runBlocking { bed.recents.record(RecentPlayback("/sdcard/test/audio/lesson.mp3", 60_000, 1, null)) }

        leaveAt(open(lesson, lengthMs = C.TIME_UNSET), 0)

        assertEquals(60_000L, savedPosition(lesson))
    }

    @Test
    fun seekingBeforeTheSavedPositionIsFound_keepsTheSeek() {
        val answer = CompletableDeferred<String?>()
        val slow = AudioTestBed(
            object : MediaIdentityRepository {
                override suspend fun resolve(path: String): String? = answer.await()

                override suspend fun onMoved(from: String, to: String) = Unit
            },
        )
        runBlocking { slow.recents.record(RecentPlayback("/sdcard/test/audio/lesson.mp3", 60_000, 1, null)) }
        val playback = open(lesson, bed = slow)
        playback.seekTo(10_000)

        answer.complete(null)
        settle()

        assertEquals(10_000L, player.currentPosition)
        assertTrue(player.isPlaying)
    }

    @Test
    fun aStateRestoredFromTheScreen_winsOverTheSavedPosition() {
        leaveAt(open(lesson), 60_000)

        open(lesson, saved = ResumePoint(lesson.mediaId, 90_000, playing = false, speed = 1.5f, repeat = RepeatMode.ALL, shuffle = false))

        assertEquals(90_000L, player.currentPosition)
        assertEquals(false, player.playWhenReady)
    }

    @Test
    fun openingTheFileAlreadyPlaying_doesNotInterruptIt() {
        val playback = open(lesson, listOf(lesson, next))
        player.reach(60_000)

        playback.show(listOf(lesson, next), lesson)
        settle()

        assertEquals(60_000L, player.currentPosition)
        assertTrue(player.isPlaying)
    }
}
