package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import com.doggy.clip_manager.core.extension.OpenRequest
import kotlinx.coroutines.runBlocking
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

private const val SAVE_SCENE = "장면 저장"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi", shadows = [ShadowTrackPlayer::class])
class PlayerSaveSceneTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val fixture = PlayerFixture()
    private val player by lazy { ShownPlayer(rule, fixture) }
    private val scenes = mutableListOf<Pair<String, Long>>()

    @Before
    fun listenForScenes() {
        ShadowTrackPlayer.reset()
        ShadowTrackPlayer.positionMs = 0
        player.onSaveScene = { (file, positionMs) -> scenes += file.path to positionMs }
    }

    private fun video(name: String, durationMs: Long = 20_000): File {
        ShadowTrackPlayer.durationsMs[name] = durationMs
        return temp.newFile(name)
    }

    @Test
    fun theMenuRow_savesTheShownSceneAndLetsTheVideoPlayOn() {
        val clip = video("clip.mp4")
        player.show(clip)
        ShadowTrackPlayer.positionMs = 12_340

        player.chooseInMenu(SAVE_SCENE)

        assertEquals(listOf(clip.path to 12_340L), scenes)
        assertTrue(ShadowTrackPlayer.playing)
    }

    @Test
    fun inAMergedGroup_theSceneComesFromTheFileOnTheScreen() {
        val first = video("part1.mp4")
        val second = video("part2.mp4")
        runBlocking { fixture.merge(first, second) }
        player.show(first)
        player.await { player.lengthMs == 40_000L }
        player.seekTo(25_000)
        player.awaitPlaying(second)

        player.chooseInMenu(SAVE_SCENE)

        assertEquals(listOf(second.path to 5_000L), scenes)
    }

    @Test
    fun aVideoThatCannotOpen_hasNoSceneToSave() {
        player.show(video("clip.mp4"))
        val broken = video("broken.mp4")
        ShadowTrackPlayer.unreadable += broken.name
        player.navigator.open(OpenRequest.Video(broken.path))
        player.await { player.shows("파일을 열 수 없습니다") }

        player.tap(Desc.MORE)

        assertTrue(player.shows("재생 속도"))
        assertFalse(player.shows(SAVE_SCENE))
    }
}
