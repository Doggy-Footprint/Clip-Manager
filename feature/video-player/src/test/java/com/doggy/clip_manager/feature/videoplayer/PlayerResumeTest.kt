package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.doggy.clip_manager.core.model.RecentPlayback
import com.doggy.clip_manager.feature.videoplayer.engine.SeekMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
class PlayerResumeTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val player by lazy { ShownPlayer(rule) }
    private val recents get() = player.fixture.recents

    @Before
    fun resetNativePlayer() {
        ShadowTrackPlayer.reset()
        ShadowTrackPlayer.durationMs = 60_000
    }

    @Test
    fun aFileThatAnotherAppMoved_continuesWhereItWasLeft() {
        val video = temp.newFile("clip.mp4")
        player.fixture.identify(video)
        runBlocking { recents.record(RecentPlayback("/old/place/clip.mp4", 25_000, playedAtMs = 1, player.fixture.fingerprintOf(video))) }

        player.show(video)

        assertEquals(25_000L to SeekMode.EXACT.nativeValue, ShadowTrackPlayer.seeks.single())
    }

    @Test
    fun aFileThatCannotBeIdentified_continuesByItsPath() {
        val video = temp.newFile("clip.mp4")
        runBlocking { recents.record(RecentPlayback(video.path, 25_000, playedAtMs = 1)) }

        player.show(video)

        assertEquals(25_000L to SeekMode.EXACT.nativeValue, ShadowTrackPlayer.seeks.single())
    }

    @Test
    fun aVideoNeverPlayedBefore_startsAtItsBeginning() {
        player.show(temp.newFile("clip.mp4"))

        assertTrue(ShadowTrackPlayer.seeks.isEmpty())
    }

    @Test
    fun thePositionIsSavedWithTheContent_soTheNextLaunchFindsItUnderAnotherPath() {
        val video = temp.newFile("clip.mp4")
        player.fixture.identify(video)
        player.show(video)
        ShadowTrackPlayer.positionMs = 31_000

        val moved = File(temp.newFolder("elsewhere"), "renamed.mp4")
        player.navigator.closeVideo()
        rule.waitForIdle()
        assertTrue(video.renameTo(moved))
        player.fixture.identities.setFingerprint(moved.path, player.fixture.fingerprintOf(video))
        player.restartTheApp(moved)

        assertEquals(31_000L to SeekMode.EXACT.nativeValue, ShadowTrackPlayer.seeks.last())
    }

    @Test
    fun goingBackAfterResuming_returnsToTheBeginning() {
        val video = temp.newFile("clip.mp4")
        runBlocking { recents.record(RecentPlayback(video.path, 25_000, playedAtMs = 1)) }
        player.show(video)

        player.tap(Desc.SEEK_BACK)

        assertEquals(0L to SeekMode.EXACT.nativeValue, ShadowTrackPlayer.seeks.last())
    }
}
