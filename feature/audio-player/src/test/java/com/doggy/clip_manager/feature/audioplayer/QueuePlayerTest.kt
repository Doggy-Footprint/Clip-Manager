package com.doggy.clip_manager.feature.audioplayer

import android.content.Intent
import android.media.AudioManager
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class QueuePlayerTest {
    private val a = audio("a.mp3")
    private val clip = OpenRequest.File(FileOperationSource.Local(File("/sdcard/test/video/clip.mp4")))
    private val b = audio("b.ogg")
    private val c = audio("c.flac")
    private val d = audio("d.wav")
    private val audios = listOf(a, b, c, d)
    private val players = mutableListOf<ExoPlayer>()

    @After
    fun release() = players.forEach(ExoPlayer::release)

    private fun at(current: OpenRequest.File, repeat: RepeatMode = RepeatMode.OFF, seed: Int = 7, queue: List<OpenRequest.File> = audios) =
        testPlayer(seed).also {
            players += it
            it.repeatMode = repeat.playerMode
            it.setMediaItems(queue.map(OpenRequest.File::mediaItem), queue.indexOf(current), C.TIME_UNSET)
        }

    private fun ExoPlayer.current(queue: List<OpenRequest.File> = audios) = queue.first { it.mediaId == currentMediaItem?.mediaId }

    private fun ExoPlayer.walk(steps: Int) = listOf(current()) + List(steps) { seekToNext().let { current() } }

    @Test
    fun queueAround_listsTheSameKindInQueueOrder() {
        assertEquals(listOf(a, b, c, d), FakeNavigator(c, listOf(a, clip, b, c, d)).queueAround(c))
        assertEquals(listOf(b), FakeNavigator(b).queueAround(b))
    }

    @Test
    fun repeatOff_nextStopsAtTheLastFile() {
        val player = at(c)

        assertEquals(listOf(c, d, d), player.walk(2))
        assertFalse(player.hasNextMediaItem())
    }

    @Test
    fun repeatAll_nextWrapsFromTheLastToTheFirst() {
        assertEquals(listOf(d, a), at(d, RepeatMode.ALL).walk(1))
    }

    @Test
    fun repeatOne_nextStillMovesToTheNeighbor() {
        assertEquals(listOf(b, c), at(b, RepeatMode.ONE).walk(1))
    }

    @Test
    fun previous_goesToThePreviousFileEvenLateInTheTrack() {
        val player = at(c)
        player.seekTo(player.currentMediaItemIndex, 60_000)

        player.seekToPrevious()

        assertEquals(b, player.current())
    }

    @Test
    fun skippingWhilePaused_startsPlayingTheNextFile() {
        val player = at(b)
        player.pause()

        player.seekToNext()

        assertTrue(player.playWhenReady)
    }

    @Test
    fun shuffle_playsEveryFileOnceFromTheCurrentThenStops() {
        val player = at(b, seed = 3)
        player.shuffleModeEnabled = true

        val played = player.walk(3)

        assertEquals(b, played.first())
        assertEquals(audios.toSet(), played.toSet())
        assertFalse(player.hasNextMediaItem())
    }

    @Test
    fun shuffle_theSameSeedAlwaysPlaysTheSameOrder() {
        val walks = List(40) { at(a, seed = 11).apply { shuffleModeEnabled = true }.walk(3) }

        assertEquals(listOf(walks.first()), walks.distinct())
    }

    @Test
    fun shuffle_buttonsWalkTheShuffledOrderBothWays() {
        val player = at(a, seed = 11)
        player.shuffleModeEnabled = true
        assertFalse(player.hasPreviousMediaItem())

        player.seekToNext()
        val target = player.current()
        player.seekToPrevious()

        assertNotEquals(a, target)
        assertEquals(a, player.current())
    }

    @Test
    fun shuffleOn_previousGoesToTheFilePlayingBeforeShuffleWasTurnedOn() {
        val player = at(a, seed = 11)
        player.seekToNext()
        player.shuffleModeEnabled = true
        assertTrue(player.hasPreviousMediaItem())

        player.seekToPrevious()

        assertEquals(a, player.current())
    }

    @Test
    fun shuffleOn_previousGoesBackOnlyToTheFilePlayedJustBefore() {
        val player = at(a, seed = 11)
        repeat(2) { player.seekToNext() }
        player.shuffleModeEnabled = true

        player.seekToPrevious()

        assertEquals(b, player.current())
        assertFalse(player.hasPreviousMediaItem())
    }

    @Test
    fun shuffleOn_previousAfterAShuffledNextReturnsThroughTheEarlierFiles() {
        val player = at(a, seed = 11)
        player.seekToNext()
        player.shuffleModeEnabled = true
        player.seekToNext()
        val shuffled = player.current()

        val back = List(2) { player.seekToPrevious().let { player.current() } }

        assertTrue(shuffled in listOf(c, d))
        assertEquals(listOf(b, a), back)
    }

    @Test
    fun shuffleOn_aFileRevisitedLaterCountsOnlyAtItsLatestPlay() {
        val player = at(a, seed = 11)
        repeat(2) { player.seekToNext() }
        player.seekToPrevious()
        player.shuffleModeEnabled = true

        player.seekToPrevious()

        assertEquals(c, player.current())
        assertFalse(player.hasPreviousMediaItem())
    }

    @Test
    fun shuffleOnAtTheLastFile_playsEveryFileButTheOneJustBeforeAgain() {
        val player = at(a, seed = 11)
        repeat(3) { player.seekToNext() }
        player.shuffleModeEnabled = true
        assertTrue(player.hasNextMediaItem())

        val ahead = player.walk(2)

        assertEquals(d, ahead.first())
        assertEquals(setOf(a, b, d), ahead.toSet())
        assertFalse(player.hasNextMediaItem())
    }

    @Test
    fun aPlaylistChangeWhileShuffled_keepsTheHistorySinceShuffleWasTurnedOn() {
        val player = at(a, seed = 11)
        repeat(2) { player.seekToNext() }
        player.shuffleModeEnabled = true
        player.seekToNext()
        val shuffled = player.current()
        val grown = audios + audio("e.mp3")

        player.setMediaItems(grown.map(OpenRequest.File::mediaItem), grown.indexOf(shuffled), C.TIME_UNSET)
        val back = List(2) { player.seekToPrevious().let { player.current(grown) } }

        assertTrue(shuffled in listOf(a, d))
        assertEquals(listOf(c, b), back)
        assertFalse(player.hasPreviousMediaItem())
    }

    @Test
    fun aFileRevisitedWhileShuffled_countsOnlyAtItsLatestPlayAfterAPlaylistChange() {
        val player = at(a, seed = 11)
        player.shuffleModeEnabled = true
        val (second, third) = player.walk(2).drop(1)
        player.seekToPrevious()
        player.seekToNext()
        val grown = audios + audio("e.mp3")

        player.setMediaItems(grown.map(OpenRequest.File::mediaItem), grown.indexOf(third), C.TIME_UNSET)
        val back = List(2) { player.seekToPrevious().let { player.current(grown) } }

        assertEquals(listOf(second, a), back)
        assertFalse(player.hasPreviousMediaItem())
    }

    @Test
    fun shuffleOnAgain_keepsOnlyTheFilePlayedJustBefore() {
        val player = at(a, seed = 11)
        player.seekToNext()
        player.shuffleModeEnabled = true
        player.seekToNext()
        val shuffled = player.current()
        player.shuffleModeEnabled = false
        player.shuffleModeEnabled = true

        player.seekToPrevious()

        assertNotEquals(b, shuffled)
        assertEquals(b, player.current())
        assertFalse(player.hasPreviousMediaItem())
    }

    @Test
    fun shuffleOff_afterHistoryKeepsTheFileAndFollowsQueueOrder() {
        val player = at(a, seed = 11)
        player.seekToNext()
        player.shuffleModeEnabled = true
        player.seekToNext()
        val shuffled = player.current()

        player.shuffleModeEnabled = false

        assertEquals(shuffled, player.current())
        val index = audios.indexOf(shuffled)
        assertEquals(audios[index - 1], audios[player.previousMediaItemIndex])
        assertEquals(audios.getOrNull(index + 1), audios.getOrNull(player.nextMediaItemIndex))
    }

    @Test
    fun shuffleWithRepeatOne_previousStillGoesToTheFilePlayedBefore() {
        val player = at(a, RepeatMode.ONE, seed = 11)
        player.seekToNext()
        player.shuffleModeEnabled = true

        player.seekToPrevious()

        assertEquals(a, player.current())
    }

    @Test
    fun shuffleWithRepeatAll_noHistoryPreviousWrapsToTheLastOfTheShuffledOrder() {
        val player = at(b, RepeatMode.ALL, seed = 11)
        player.shuffleModeEnabled = true
        val last = audios[player.currentTimeline.getLastWindowIndex(true)]
        assertTrue(player.hasPreviousMediaItem())

        player.seekToPrevious()

        assertNotEquals(b, last)
        assertEquals(last, player.current())
    }

    @Test
    fun pickingAnotherFileWhileShuffled_startsANewRoundWithNoHistory() {
        val player = at(a, seed = 11)
        player.shuffleModeEnabled = true
        player.seekToNext()
        assertNotEquals(d, player.current())

        player.setMediaItems(audios.map(OpenRequest.File::mediaItem), audios.indexOf(d), C.TIME_UNSET)

        assertFalse(player.hasPreviousMediaItem())
        assertEquals(audios.toSet(), player.walk(3).toSet())
    }

    @Test
    fun shuffleOff_returnsToQueueOrder() {
        val player = at(b, seed = 11)
        player.shuffleModeEnabled = true

        player.shuffleModeEnabled = false

        assertEquals(a, audios[player.previousMediaItemIndex])
        assertEquals(c, audios[player.nextMediaItemIndex])
    }

    @Test
    fun shuffleWithRepeatAll_reshufflesEachRoundWithoutAnImmediateRepeat() {
        val player = at(b, RepeatMode.ALL, seed = 5)
        player.shuffleModeEnabled = true

        val rounds = player.walk(15).chunked(4)

        rounds.forEach { assertEquals(audios.toSet(), it.toSet()) }
        rounds.zipWithNext().forEach { (before, after) -> assertNotEquals(before.last(), after.first()) }
        assertTrue(rounds.distinct().size > 1)
    }

    @Test
    fun aNewPlaylistWhileShuffled_startsItsOrderAtItsCurrentFile() {
        val player = at(a, seed = 2)
        player.shuffleModeEnabled = true
        val other = listOf(audio("x.mp3"), audio("y.mp3"), audio("z.mp3"))

        player.setMediaItems(other.map(OpenRequest.File::mediaItem), 1, C.TIME_UNSET)

        assertFalse(player.hasPreviousMediaItem())
        assertEquals(other.toSet(), (listOf(player.current(other)) + List(2) { player.seekToNext().let { player.current(other) } }).toSet())
    }

    @Test
    fun headphonesUnplugged_pausesPlayback() {
        val player = at(b)
        player.play()
        shadowOf(player.playbackLooper).idle()

        appContext.sendBroadcast(Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(player.playWhenReady)
    }

    @Test
    fun archivedFiles_areExtractedOnlyWhenThePlayerLoadsThem() {
        val extracted = CopyOnWriteArrayList<String>()
        val album = File(appContext.cacheDir, "album.zip")
        val tracks = listOf("1.mp3", "2.mp3").map { OpenRequest.File(FileOperationSource.Archived(album, it)) }
        val player = testPlayer { source ->
            extracted += (source as FileOperationSource.Archived).path
            File(appContext.cacheDir, "extracted.mp3").apply { writeBytes(ByteArray(1)) }
        }.also { players += it }
        player.setMediaItems(tracks.map(OpenRequest.File::mediaItem))
        assertEquals(emptyList<String>(), extracted)

        player.prepare()
        awaitUntil { player.playerError != null }

        assertEquals(listOf("1.mp3"), extracted)
    }

    @Test
    fun aCoverFoundWhileAnArchivedFileIsLoaded_doesNotLoadItAgain() {
        val extracted = CopyOnWriteArrayList<String>()
        val track = OpenRequest.File(FileOperationSource.Archived(File(appContext.cacheDir, "album.zip"), "1.wav"))
        val player = testPlayer { source ->
            extracted += (source as FileOperationSource.Archived).path
            fileOf("extracted.wav", silentWav(seconds = 5))
        }.also { players += it }
        player.setMediaItem(track.mediaItem())
        player.prepare()
        awaitUntil { player.duration != C.TIME_UNSET }

        player.replaceMediaItem(0, track.mediaItem(voiceCover = byteArrayOf(1, 2, 3)))
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)

        assertEquals(listOf("1.wav"), extracted)
        assertEquals(5_000L, player.duration)
        assertArrayEquals(byteArrayOf(1, 2, 3), player.mediaMetadata.artworkData)
    }

    private fun silentWav(seconds: Int): ByteArray {
        val rate = 8_000
        val samples = rate * 2 * seconds
        return ByteBuffer.allocate(44 + samples).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(36 + samples).put("WAVEfmt ".toByteArray())
            .putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(samples)
            .array()
    }
}
