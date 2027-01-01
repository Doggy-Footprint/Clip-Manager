package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.repository.RecentPlaybackRepository
import com.doggy.clip_manager.core.model.RecentPlayback
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestRecentPlaybackRepository
import com.doggy.clip_manager.feature.videoplayer.engine.SeekMode
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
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

private const val TIMEOUT_MS = 5_000L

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
    fun thePositionIsSavedEvenIfThePlayerIsGoneBeforeItIsWritten() {
        val written = mutableListOf<Long>()
        val slow = object : RecentPlaybackRepository by TestRecentPlaybackRepository() {
            override suspend fun record(playback: RecentPlayback) {
                yield()
                written += playback.lastPositionMs
            }
        }
        val viewModel = PlayerFixture(slow).viewModel()
        viewModel.open(temp.newFile("clip.mp4").path)
        rule.waitRunningMain(TIMEOUT_MS) { viewModel.playback.opened }
        ShadowTrackPlayer.positionMs = 31_000

        viewModel.saveProgress()
        viewModel.viewModelScope.cancel()

        rule.waitRunningMain(TIMEOUT_MS) { written.isNotEmpty() }
        assertEquals(listOf(31_000L), written)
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
