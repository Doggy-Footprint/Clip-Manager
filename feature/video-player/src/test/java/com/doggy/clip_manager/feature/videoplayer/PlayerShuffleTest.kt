package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.espresso.Espresso.pressBack
import kotlinx.coroutines.flow.first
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
class PlayerShuffleTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val player by lazy { ShownPlayer(rule) }
    private lateinit var videos: List<File>

    @Before
    fun prepareFiveVideos() {
        ShadowTrackPlayer.reset()
        videos = (1..5).map { temp.newFile("video$it.mp4") }
    }

    private fun set(edit: PlayerSettings.() -> PlayerSettings) = runBlocking { player.fixture.settings.update(edit) }

    private fun showThird() = player.show(videos[2], *videos.toTypedArray())

    private fun finishAndSeeWhatFollows(): String? {
        val finished = player.shownName
        player.playToTheEnd()
        player.await { player.shownName != finished && ShadowTrackPlayer.playing && ShadowTrackPlayer.playingFile == player.shownName }
        return player.shownName
    }

    @Test
    fun shuffledPlayback_goesThroughEveryVideoOnce_andThenStops() {
        set { copy(shuffle = true) }
        showThird()

        val played = listOf(player.shownName) + (1..4).map { finishAndSeeWhatFollows() }

        assertEquals(videos.map { it.name }.toSet(), played.toSet())
        player.playToTheEnd()
        player.await { !ShadowTrackPlayer.playing }
        assertEquals(played.last(), player.shownName)
    }

    @Test
    fun shuffleWithRepeatAll_startsAnotherRoundWithoutRepeatingTheVideoThatJustEnded() {
        set { copy(shuffle = true, repeat = RepeatMode.ALL) }
        showThird()
        val firstRound = listOf(player.shownName) + (1..4).map { finishAndSeeWhatFollows() }

        val secondRound = listOf(firstRound.last()) + (1..4).map { finishAndSeeWhatFollows() }

        assertEquals(videos.map { it.name }.toSet(), secondRound.toSet())
    }

    @Test
    fun previous_goesBackThroughTheShuffledOrder() {
        set { copy(shuffle = true) }
        showThird()
        rule.onNode(desc(Desc.PREVIOUS)).assertIsNotEnabled()

        player.tap(Desc.NEXT)
        player.await { ShadowTrackPlayer.playing && ShadowTrackPlayer.playingFile == player.shownName && player.shownName != "video3.mp4" }
        player.tap(Desc.PREVIOUS)

        player.awaitPlaying(videos[2])
    }

    @Test
    fun next_worksOnTheLastVideoOfTheListWhileShuffling() {
        set { copy(shuffle = true) }

        player.show(videos[4], *videos.toTypedArray())

        rule.onNode(desc(Desc.NEXT)).assertIsEnabled()
    }

    @Test
    fun turningShuffleOff_goesOnInTheOrderOfTheList() {
        set { copy(shuffle = true) }
        showThird()

        player.chooseInMenu("무작위 재생")
        player.await { runBlocking { !player.fixture.settings.settings.first().shuffle } }
        pressBack()
        rule.waitForIdle()

        assertEquals("video4.mp4", finishAndSeeWhatFollows())
    }

    @Test
    fun repeatAndShuffleChosenInTheMenu_areStillOnAfterTheAppRestarts() {
        showThird()
        player.chooseInMenu("무작위 재생")
        rule.onNodeWithText("전체 반복").performScrollTo().performClick()

        val restarted = player.fixture.viewModel()

        player.await { restarted.settings == PlayerSettings(RepeatMode.ALL, shuffle = true) }
        assertTrue(restarted.settings.shuffle)
    }
}
