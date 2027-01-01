package com.doggy.clip_manager.feature.audioplayer

import android.app.Activity
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-160dpi")
class FloatingToggleTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val bed = AudioTestBed()
    private var playback: AudioPlayback? = null

    @After
    fun end() {
        playback?.close()
    }

    private fun show(allowed: Boolean) {
        allowOverlay(allowed)
        playback = rule.setScreen(FakeNavigator(audio("lesson.mp3")), FakePlayer(), bed)
        rule.waitForIdle()
    }

    private fun toggle() = rule.onNodeWithContentDescription("떠 있는 플레이어")

    private fun wanted() = runBlocking { bed.settings.floating.first() }

    private fun returnFromSettings(allowed: Boolean) {
        rule.onNodeWithText("설정 열기").performClick()
        val asked = checkNotNull(shadowOf(rule.activity).nextStartedActivityForResult).intent
        assertEquals(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, asked.action)
        assertEquals("package:${appContext.packageName}", asked.dataString)
        allowOverlay(allowed)
        rule.runOnUiThread { shadowOf(rule.activity).receiveResult(asked, Activity.RESULT_CANCELED, null) }
        rule.waitForIdle()
    }

    @Test
    fun openingThePlayer_asksForNothing() {
        show(allowed = false)

        rule.onNodeWithText("다른 앱 위에 표시").assertDoesNotExist()
        assertNull(shadowOf(rule.activity).nextStartedActivityForResult)
        toggle().assertIsOff()
    }

    @Test
    fun turningItOnWithoutThePermission_explainsWhyBeforeOpeningSettings() {
        show(allowed = false)

        toggle().performClick()

        rule.onNodeWithText("다른 앱을 쓰는 동안", substring = true).assertExists()
        assertNull(shadowOf(rule.activity).nextStartedActivityForResult)
        assertFalse(wanted())
    }

    @Test
    fun allowedInSettings_turnsOn() {
        show(allowed = false)
        toggle().performClick()

        returnFromSettings(allowed = true)

        assertTrue(wanted())
        toggle().assertIsOn()
    }

    @Test
    fun refusedInSettings_staysOff() {
        show(allowed = false)
        toggle().performClick()

        returnFromSettings(allowed = false)

        assertFalse(wanted())
        toggle().assertIsOff()
    }

    @Test
    fun cancellingTheExplanation_staysOff() {
        show(allowed = false)
        toggle().performClick()

        rule.onNodeWithText("취소").performClick()

        rule.onNodeWithText("다른 앱 위에 표시").assertDoesNotExist()
        assertFalse(wanted())
    }

    @Test
    fun alreadyAllowed_turnsOnAndOffDirectly() {
        show(allowed = true)

        toggle().performClick()
        rule.waitForIdle()
        toggle().assertIsOn()
        toggle().performClick()
        rule.waitForIdle()

        toggle().assertIsOff()
        rule.onNodeWithText("다른 앱 위에 표시").assertDoesNotExist()
    }

    @Test
    fun revokedWhileOn_showsOff() {
        show(allowed = true)
        toggle().performClick()
        rule.waitForIdle()

        allowOverlay(false)
        rule.waitForIdle()

        toggle().assertIsOff()
    }

    @Test
    @Config(sdk = [25])
    fun anAndroidWithoutOverlayWindowsForApps_hidesTheToggle() {
        show(allowed = true)

        toggle().assertDoesNotExist()
    }
}
