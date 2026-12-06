package com.doggy.clip_manager.feature.audioplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi")
class PlaybackStateTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val tone = audio("tone.mp3")
    private val players = mutableListOf<ExoPlayer>()

    @After
    fun release() = players.forEach(ExoPlayer::release)

    private fun exo() = testPlayer().also { players += it }

    private fun longSilentAdts(frames: Int) = OpenRequest.File(
        FileOperationSource.Local(
            File(appContext.cacheDir, "long_silence.aac").apply {
                writeBytes(ByteArray(frames * SILENT_ADTS_FRAME.size) { SILENT_ADTS_FRAME[it % SILENT_ADTS_FRAME.size] })
            },
        ),
    )

    private fun unreadable(name: String) = OpenRequest.File(
        FileOperationSource.Local(File(appContext.cacheDir, name).apply { writeBytes(ByteArray(1)) }),
    )

    @Test
    fun nothingLoaded_isIdle() {
        assertEquals(PlaybackState.Idle, exo().playback())
    }

    @Test
    fun loading_isPreparingUntilTheDurationIsKnown() {
        val player = exo()

        player.setMediaItem(tone.mediaItem())
        player.prepare()

        assertEquals(PlaybackState.Preparing, player.playback())
    }

    @Test
    fun ready_playsOrPausesWithTheFileDuration() {
        val player = FakePlayer(tone, durationMs = 3_000)
        assertEquals(PlaybackState.Paused(3_000), player.playback())

        player.play()

        assertEquals(PlaybackState.Playing(3_000), player.playback())
    }

    @Test
    fun anotherAppTakingAudioFocus_showsPausedWhilePlayWhenReadyHolds() {
        val player = FakePlayer(tone, durationMs = 3_000)

        player.update {
            setPlayWhenReady(true, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            setPlaybackSuppressionReason(Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS)
        }

        assertEquals(PlaybackState.Paused(3_000), player.playback())
    }

    @Test
    fun theEnd_isCompletedAtTheDuration() {
        val player = FakePlayer(tone, durationMs = 3_000)

        player.update { setPlaybackState(Player.STATE_ENDED) }

        assertEquals(PlaybackState.Completed(3_000), player.playback())
    }

    @Test
    fun aPlayerError_isAnError() {
        val player = FakePlayer(tone)

        player.update {
            setPlaybackState(Player.STATE_IDLE)
            setPlayerError(PlaybackException("unreadable", null, PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND))
        }

        assertEquals(PlaybackState.Error, player.playback())
    }

    @Test
    fun unopenableSources_landInTheErrorStateWithoutThrowing() {
        val sources = listOf(
            unreadable("one_byte.mp3").mediaItem(),
            audio("missing.mp3").mediaItem(),
            MediaItem.fromUri("content://com.doggy.clip_manager.revoked/tone.mp3"),
        )
        sources.forEach { item ->
            val player = exo()
            player.setMediaItem(item)
            player.prepare()
            player.play()

            awaitUntil { player.playerError != null }

            assertEquals(PlaybackState.Error, player.playback())
        }
    }

    @Test
    fun longAdtsAac_knowsItsLengthAndSeeksBeforeItIsFullyRead() {
        val frames = 100_000
        val lengthMs = frames * ADTS_FRAME_SAMPLES * 1_000L / SILENT_ADTS_RATE
        val player = exo()

        player.setMediaItem(longSilentAdts(frames).mediaItem())
        player.prepare()
        awaitUntil({ "still ${player.playback()} in state ${player.playbackState}" }) {
            player.playback() is PlaybackState.Loaded || player.playerError != null
        }

        val playback = player.playback()
        assertTrue("$playback", playback is PlaybackState.Loaded && abs(playback.durationMs - lengthMs) < lengthMs / 100)
        assertTrue(player.isCurrentMediaItemSeekable)
    }

    @Test
    fun anUnreadableFile_showsOpenFailed() {
        val file = unreadable("one_byte.mp3")
        rule.setScreen(FakeNavigator(file), exo())

        rule.waitRunningMain(5_000) { rule.onAllNodesWithText("파일을 열 수 없습니다").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun atTheEnd_playRestartsFromTheStart() {
        val player = FakePlayer(tone, durationMs = 3_000).apply { update { setPlaybackState(Player.STATE_ENDED) } }
        rule.setScreen(FakeNavigator(tone), player)

        rule.onNodeWithContentDescription("재생").performClick()

        assertEquals(PlaybackState.Playing(3_000), player.playback())
        assertEquals(0L, player.currentPosition)
    }

    @Test
    fun seekingAfterTheEnd_pausesAtTheTarget() {
        val player = FakePlayer(tone, durationMs = 3_000).apply {
            update {
                setPlayWhenReady(true, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
                setPlaybackState(Player.STATE_ENDED)
            }
        }
        rule.setScreen(FakeNavigator(tone), player)

        rule.onNodeWithTag(SEEK_SLIDER_TAG).performTouchInput {
            down(center)
            moveBy(Offset(-width / 6f, 0f))
            up()
        }

        assertEquals(PlaybackState.Paused(3_000), player.playback())
        assertTrue(player.currentPosition in 500L..1_500L)
    }
}

private const val ADTS_FRAME_SAMPLES = 1_024
private const val SILENT_ADTS_RATE = 8_000
private val SILENT_ADTS_FRAME = byteArrayOf(
    0xFF.toByte(), 0xF1.toByte(), 0x6C, 0x40, 0x01, 0x7F, 0xFC.toByte(), 0x01, 0x18, 0x20, 0x07,
)
