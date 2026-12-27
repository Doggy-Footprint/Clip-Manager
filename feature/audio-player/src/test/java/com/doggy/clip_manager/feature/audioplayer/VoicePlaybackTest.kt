package com.doggy.clip_manager.feature.audioplayer

import android.graphics.Color
import android.net.Uri
import androidx.media3.common.Player
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class VoicePlaybackTest {
    private val bed = AudioTestBed()
    private val player = FakePlayer()
    private val playback = bed.playback(player)
    private val sound = "sound".toByteArray()
    private val zip = zipOf(
        "work.zip",
        "01.mp3" to sound,
        "01.ko.srt" to srt(1 to "하나", 4 to "둘").toByteArray(),
        "01.ja.srt" to srt(1 to "いち", 4 to "に").toByteArray(),
        "02.mp3" to "other sound".toByteArray(),
        "1.png" to picture(Color.RED),
        "2.png" to picture(Color.BLUE),
    )
    private val first = OpenRequest.File(FileOperationSource.Archived(zip, "01.mp3"))
    private val second = OpenRequest.File(FileOperationSource.Archived(zip, "02.mp3"))
    private val work = workOf(zip)

    @After
    fun end() = playback.close()

    private val now: NowPlaying get() = checkNotNull(playback.state.value)

    private fun Player.ids() = List(mediaItemCount) { getMediaItemAt(it).mediaId }

    private fun playWork() {
        playback.show(listOf(first, second, work), first)
        awaitUntil { now.voice.lines.isNotEmpty() && now.voice.cover != null && now.fingerprint != null }
    }

    private fun runOn(positionMs: Long) {
        player.reach(positionMs)
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun zipsBesidePlainFiles_neverEnterThePlayer() {
        val before = audio("a.mp3")
        val after = audio("b.mp3")

        playback.show(listOf(work, before, workOf(File("/sdcard/test/audio/other.zip")), after), before)
        ShadowLooper.idleMainLooper()

        assertEquals(listOf(before.mediaId, after.mediaId), player.ids())
        assertEquals(before, now.current)
        player.finishTrack()
        ShadowLooper.idleMainLooper()
        assertEquals(after, now.current)
        assertFalse(now.canNext)
    }

    @Test
    fun aPlainFileAfterAZip_isTheOneThatPlays() {
        val after = audio("b.mp3")

        playback.show(listOf(audio("a.mp3"), work, after), after)

        assertEquals(after.mediaId, player.currentMediaItem?.mediaId)
    }

    @Test
    fun openingAZipItself_startsNoPlayer() {
        playback.show(listOf(work, audio("a.mp3")), work)

        assertNull(playback.player)
        assertNull(playback.state.value)
    }

    @Test
    fun theLine_followsThePositionAndReachesTheFloatingWindow() {
        playWork()
        assertEquals(-1 to null, now.lineIndex to now.subtitleLine)

        runOn(1_500)
        assertEquals(0 to "하나", now.lineIndex to now.subtitleLine)
        runOn(4_000)

        assertEquals(1 to "둘", now.lineIndex to now.subtitleLine)
    }

    @Test
    fun choosingAnotherSubtitle_changesTheLineWithoutMovingPlayback() {
        playWork()
        runOn(1_500)

        playback.chooseSubtitle(now.voice.subtitles.first { it.language == "ja" })
        awaitUntil { now.subtitleLine == "いち" }

        assertEquals(1_500L, player.currentPosition)
        assertTrue(player.isPlaying)
    }

    @Test
    fun aTrackWithoutASubtitle_playsAndKeepsNoOldLines() {
        playWork()
        runOn(1_500)

        playback.next()
        awaitUntil { now.fingerprint != null && now.voice.cover != null }

        assertEquals(second, now.current)
        assertTrue(player.isPlaying)
        assertEquals(emptyList<SubtitleLine>(), now.voice.lines)
        assertNull(now.subtitleLine)
    }

    @Test
    fun theFirstPicture_isTheCoverInTheNotification() {
        playWork()

        assertNotNull(player.mediaMetadata.artworkData)
        assertEquals(listOf("1.png", "2.png"), now.pictures.map { it.name })
    }

    @Test
    fun aCoverChosenForATrack_winsOverThePicturesInTheZip() {
        val fingerprint = runBlocking { checkNotNull(bed.library.identify(first.source)?.fingerprint) }
        bed.covers.choose(fingerprint, FileOperationSource.Local(fileOf("mine.png", picture(Color.GREEN))))
        awaitUntil { bed.covers.change.value != CoverChange.RUNNING }

        playWork()
        awaitUntil { player.mediaMetadata.artworkUri != null }

        assertNull(player.mediaMetadata.artworkData)
        val cover = (now.pictures.single() as FileOperationSource.Local).file
        assertEquals(Uri.fromFile(cover), player.mediaMetadata.artworkUri)
        assertEquals(File(appContext.noBackupFilesDir, "audio_covers"), cover.parentFile?.parentFile)
    }

    @Test
    fun everyTrack_keepsItsOwnPositionBookmarksAndFavorite() {
        playWork()
        val firstPrint = checkNotNull(now.fingerprint)
        runOn(60_000)
        playback.addBookmark()
        playback.toggleFavorite()
        awaitUntil { now.details.favorite && now.details.bookmarks.size == 1 }

        playback.next()
        awaitUntil { now.current == second && now.fingerprint != null }

        assertTrue(now.fingerprint != firstPrint)
        assertFalse(now.details.favorite)
        assertEquals(0, now.details.bookmarks.size)
        assertEquals(0L, player.currentPosition)
        playback.previous()
        awaitUntil { now.current == first && now.details.favorite }
        assertEquals(60_000L, player.currentPosition)
        assertTrue(runBlocking { bed.fileInfo.observe(firstPrint).first().favorite })
        playback.toggleFavorite()
        awaitUntil { !now.details.favorite }
    }

    @Test
    fun favoriteTrack_canBeFoundInItsArchive() {
        playWork()
        awaitUntil { now.fingerprint != null }
        assertEquals(emptyMap<Any, Any>(), runBlocking { bed.fileInfo.observeFavoritesInArchives().first() })

        playback.toggleFavorite()
        awaitUntil { now.details.favorite }

        assertEquals(setOf(first.source), runBlocking { bed.fileInfo.observeFavoritesInArchives().first() }.keys)
    }

    @Test
    fun favoriteTrackOfAZipInsideAZip_isNotLookedForInTheTemporaryCopy() {
        val outer = zipOf("outer.zip", "work.zip" to zip.readBytes())
        val track = runBlocking { bed.voices.work(FileOperationSource.Archived(outer, "work.zip")) }.tracks.first()
        playback.show(listOf(track), track)
        awaitUntil { now.fingerprint != null }

        playback.toggleFavorite()
        awaitUntil { now.details.favorite }

        assertEquals(emptyMap<Any, Any>(), runBlocking { bed.fileInfo.observeFavoritesInArchives().first() })
    }
}
