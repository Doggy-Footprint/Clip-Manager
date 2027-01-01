package com.doggy.clip_manager.feature.audioplayer

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsNotEnabled
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import com.doggy.clip_manager.core.testing.repository.TestAppSettingsRepository
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-160dpi")
class FloatingPlayerTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val first = audio("first.mp3")
    private val second = audio("second.mp3")
    private val bed = AudioTestBed()
    private val player = FakePlayer()
    private val playback = bed.playback(player)
    private val service = MainScope()

    @Before
    fun play() {
        allowOverlay(true)
        rule.setContent { Spacer(Modifier) }
        playback.show(listOf(first, second), first)
        service.launch { FloatingPlayer(playback, bed.floating, TestAppSettingsRepository()).follow(appContext) }
    }

    @After
    fun end() {
        service.cancel()
        playback.close()
    }

    private fun turnOn() {
        runBlocking { bed.floating.turn(on = true) }
        rule.waitForIdle()
    }

    private fun assertFloating(shown: Boolean) {
        rule.waitForIdle()
        assertEquals(if (shown) 1 else 0, floatingWindows().size)
    }

    @Test
    fun untilTurnedOn_nothingFloats() {
        assertFloating(false)
    }

    @Test
    fun turnedOn_floatsWithTheTitleOverOtherApps() {
        turnOn()

        assertFloating(true)
        rule.onNodeWithText("first.mp3").assertExists()
    }

    @Test
    fun whileTheAppIsVisible_itStepsAside() {
        turnOn()

        playback.appVisible.value = true
        assertFloating(false)
        playback.appVisible.value = false

        assertFloating(true)
    }

    @Test
    fun aSubtitleLine_takesThePlaceOfTheTitle() {
        turnOn()

        rule.runOnIdle { player.update { setCurrentCues(CueGroup(listOf(Cue.Builder().setText("안녕하세요").build()), 0)) } }

        rule.onNodeWithText("안녕하세요").assertExists()
        rule.onNodeWithText("first.mp3").assertDoesNotExist()
    }

    @Test
    fun itsButtons_controlPlayback() {
        turnOn()
        rule.onNodeWithContentDescription("이전 파일").assertIsNotEnabled()

        rule.onNodeWithContentDescription("다음 파일").performClick()
        rule.onNodeWithText("second.mp3").assertExists()
        rule.onNodeWithContentDescription("일시정지").performClick()
        assertFalse(player.isPlaying)
        rule.onNodeWithContentDescription("재생").performClick()
        assertTrue(player.isPlaying)
        rule.onNodeWithContentDescription("이전 파일").performClick()

        rule.onNodeWithText("first.mp3").assertExists()
    }

    @Test
    fun paused_staysSoItCanGoOn() {
        turnOn()

        rule.runOnIdle { player.pause() }

        assertFloating(true)
    }

    @Test
    fun whenPlaybackEnds_itGoesAway() {
        turnOn()

        rule.runOnIdle { repeat(2) { player.finishTrack() } }

        assertFloating(false)
    }

    @Test
    fun whenPlaybackIsClosed_itGoesAway() {
        turnOn()

        rule.runOnIdle { playback.close() }

        assertFloating(false)
    }

    @Test
    fun whenThePermissionIsRevoked_itGoesAway() {
        turnOn()

        allowOverlay(false)

        assertFloating(false)
    }

    @Test
    fun withoutThePermission_nothingFloats() {
        allowOverlay(false)
        turnOn()

        assertFloating(false)
    }

    @Test
    fun turningItOffFromTheWindow_keepsPlaying() {
        turnOn()

        rule.onNodeWithContentDescription("떠 있는 플레이어 끄기").performClick()

        assertFloating(false)
        assertFalse(runBlocking { bed.settings.floating.first() })
        assertTrue(player.isPlaying)
    }

    @Test
    fun tappingTheLine_opensTheApp() {
        val app = ComponentName(appContext.packageName, "Main")
        shadowOf(appContext.packageManager).run {
            addActivityIfNotPresent(app)
            addIntentFilterForActivity(app, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        }
        turnOn()

        rule.onNodeWithText("first.mp3").performClick()

        val opened = generateSequence { shadowOf(appContext as Application).nextStartedActivity }.last()
        assertEquals(app, opened.component)
    }
}
