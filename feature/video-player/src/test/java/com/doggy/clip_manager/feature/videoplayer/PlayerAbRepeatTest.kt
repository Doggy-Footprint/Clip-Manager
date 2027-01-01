package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.doggy.clip_manager.core.extension.ClipRange
import com.doggy.clip_manager.feature.videoplayer.engine.SeekMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class PlayerAbRepeatTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val player by lazy { ShownPlayer(rule) }
    private lateinit var clip: File
    private lateinit var other: File

    @Before
    fun prepareVideos() {
        ShadowTrackPlayer.reset()
        ShadowTrackPlayer.durationMs = 60_000
        clip = temp.newFile("clip.mp4")
        other = temp.newFile("other.mp4")
    }

    private fun repeatFrom10To20Seconds() {
        player.show(clip, clip, other)
        player.chooseInMenu("구간 반복")
        player.seekTo(10_000)
        player.press("A 시작점")
        player.seekTo(20_000)
        player.press("B 끝점")
    }

    private fun startEditing(): EditStart {
        player.tap(Desc.EDIT)
        return player.edits.last()
    }

    @Test
    fun reachingB_goesBackToA_andKeepsPlaying() {
        repeatFrom10To20Seconds()
        assertTrue(player.shows("A 0:10"))
        assertTrue(player.shows("B 0:20"))
        ShadowTrackPlayer.seeks.clear()

        ShadowTrackPlayer.positionMs = 20_030

        player.await { ShadowTrackPlayer.seeks.isNotEmpty() }
        assertEquals(10_000L to SeekMode.EXACT.nativeValue, ShadowTrackPlayer.seeks.first())
        assertTrue(ShadowTrackPlayer.playing)
    }

    @Test
    fun aRangeThatEndsWithTheVideo_loopsInsteadOfGoingToTheNextVideo() {
        repeatFrom10To20Seconds()
        ShadowTrackPlayer.seeks.clear()

        player.playToTheEnd()

        player.await { ShadowTrackPlayer.seeks.isNotEmpty() }
        assertEquals(10_000L, ShadowTrackPlayer.seeks.first().first)
        assertEquals(clip.name, player.shownName)
    }

    @Test
    fun movingAPastB_clearsB() {
        repeatFrom10To20Seconds()
        player.tap(Desc.PAUSE)

        player.seekTo(30_000)
        player.press("A 0:10")

        assertTrue(player.shows("A 0:30"))
        assertTrue(player.shows("B 끝점"))
    }

    @Test
    fun bCanOnlyBeSetAfterA() {
        player.show(clip)
        player.tap(Desc.PAUSE)
        player.chooseInMenu("구간 반복")
        rule.onNodeWithText("B 끝점").assertIsNotEnabled()

        player.seekTo(10_000)
        player.press("A 시작점")
        rule.onNodeWithText("B 끝점").assertIsNotEnabled()

        player.seekTo(10_500)
        rule.onNodeWithText("B 끝점").assertIsEnabled()
    }

    @Test
    fun anotherVideo_startsWithoutARange() {
        repeatFrom10To20Seconds()

        player.tap(Desc.NEXT)
        player.awaitPlaying(other)

        assertFalse(player.shows("구간 반복"))
        assertEquals(EditStart(other.path, 60_000_000, null), startEditing())
    }

    @Test
    fun closingTheRange_playsOnPastB() {
        repeatFrom10To20Seconds()
        player.tap("구간 반복 끄기")
        ShadowTrackPlayer.seeks.clear()

        ShadowTrackPlayer.positionMs = 21_000
        player.await { player.positionMs == 21_000L }

        assertTrue(ShadowTrackPlayer.seeks.isEmpty())
        assertFalse(player.shows("A 0:10"))
    }

    @Test
    fun theEditor_opensWithTheRange_andWithoutOneWhenOnlyAIsSet() {
        repeatFrom10To20Seconds()
        assertEquals(EditStart(clip.path, 60_000_000, ClipRange(10_000_000, 20_000_000)), startEditing())

        player.tap(Desc.PAUSE)
        player.seekTo(30_000)
        player.press("A 0:10")

        assertEquals(EditStart(clip.path, 60_000_000, null), startEditing())
    }
}
