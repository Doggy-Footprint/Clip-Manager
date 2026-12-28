package com.doggy.clip_manager.ui

import android.Manifest
import android.app.Application
import android.os.Environment
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.MainActivity
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    application = HiltTestApplication::class,
    sdk = [29],
    qualifiers = "w1280dp-h800dp-land-mdpi",
    shadows = [ShadowNativePlayer::class, ShadowClockedAudioTrack::class],
)
@OptIn(ExperimentalTestApi::class)
class OpenViewerSurvivesShellTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val storage = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            val root = Environment.getExternalStorageDirectory().apply { mkdirs() }
            File(root, SONG).writeBytes(ByteArray(1))
            File(root, VIDEO).writeBytes(ByteArray(1))
            File(root, TONE).writeBytes(silentWav(seconds = 30))
        }
    }

    @get:Rule(order = 2)
    val compose = createEmptyComposeRule(effectContext = StandardTestDispatcher())

    @get:Rule(order = 3)
    val diskIo = HeldDiskIo()

    private lateinit var activity: ActivityController<MainActivity>

    @Before
    fun launch() {
        ShadowNativePlayer.playing = false
        activity = Robolectric.buildActivity(MainActivity::class.java).setup()
    }

    @After
    fun finish() {
        activity.pause().stop().destroy()
    }

    @Test
    fun rotatingToPortraitAndBack_keepsTheOpenAudioPlayer() {
        openSongAtFastSpeed()

        rotate(PORTRAIT)
        assertEquals(Placement.BELOW_FILES, viewerPlacement())
        speedShows(FAST)

        rotate(LANDSCAPE)
        assertEquals(Placement.BESIDE_FILES, viewerPlacement())
        speedShows(FAST)
    }

    @Test
    fun settingsAndBack_keepsTheOpenAudioPlayer() {
        openSongAtFastSpeed()

        clickRail(SETTINGS)
        compose.onNodeWithText(SETTINGS_GENERAL).assertIsDisplayed()
        compose.onNodeWithText(FAST).assertDoesNotExist()
        clickRail(FILES)

        speedShows(FAST)
    }

    @Test
    fun backOnSettings_leavesTheViewerOpen() {
        openSongAtFastSpeed()
        clickRail(SETTINGS)

        compose.runOnUiThread { activity.get().onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        clickRail(FILES)

        speedShows(FAST)
    }

    @Test
    fun settingsOverTheVideo_pausesIt() {
        diskIo.hold()
        open(VIDEO)
        diskIo.release()
        compose.waitRunningMain(TIMEOUT_MS) { ShadowNativePlayer.playing }

        clickRail(SETTINGS)

        assertFalse("the video kept playing under Settings", ShadowNativePlayer.playing)
    }

    @Test
    fun settingsOverTheAudioPlayer_keepsItPlaying() {
        open(TONE)
        compose.waitRunningMain(TIMEOUT_MS) { compose.onAllNodes(hasContentDescription(PAUSE)).fetchSemanticsNodes().isNotEmpty() }

        clickRail(SETTINGS)
        clickRail(FILES)

        compose.onNode(hasContentDescription(PAUSE)).assertIsDisplayed()
    }

    private fun open(name: String) {
        val row = hasText(name) and hasClickAction() and hasAnyAncestor(hasScrollAction())
        compose.waitRunningMain(TIMEOUT_MS) { compose.onAllNodes(row).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(row).performClick()
        compose.waitForIdle()
    }

    private fun openSongAtFastSpeed() {
        open(SONG)
        compose.waitRunningMain(TIMEOUT_MS) { compose.onAllNodes(speedButton()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(speedButton()).performClick()
        compose.onNodeWithText(FAST).performClick()
        speedShows(FAST)
    }

    private fun speedShows(label: String) {
        compose.waitForIdle()
        compose.onNode(speedButton() and hasText(label)).assertIsDisplayed()
    }

    private fun speedButton(): SemanticsMatcher = hasContentDescription(SPEED)

    private fun rotate(qualifiers: String) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        activity.configurationChange()
        compose.waitForIdle()
    }

    private fun viewerPlacement(): Placement {
        val viewerTop = compose.onNodeWithContentDescription(CLOSE).fetchSemanticsNode().positionInRoot.y
        val rootHeight = compose.onRoot().fetchSemanticsNode().size.height
        return if (viewerTop >= rootHeight / 2f) Placement.BELOW_FILES else Placement.BESIDE_FILES
    }

    private fun clickRail(label: String) {
        compose.onNode(hasText(label) and isSelectable()).performClick()
        compose.waitForIdle()
    }

    private enum class Placement { BESIDE_FILES, BELOW_FILES }

    private companion object {
        const val TIMEOUT_MS = 5_000L
        const val LANDSCAPE = "w1280dp-h800dp-land"
        const val PORTRAIT = "w800dp-h1280dp-port"
        const val SONG = "song.mp3"
        const val VIDEO = "clip.mp4"
        const val TONE = "tone.wav"
        const val PAUSE = "일시정지"
        const val SPEED = "재생 속도"
        const val FAST = "1.5x"
        const val CLOSE = "뒤로"
        const val FILES = "파일"
        const val SETTINGS = "설정"
        const val SETTINGS_GENERAL = "일반"
    }
}

private fun silentWav(seconds: Int, sampleRate: Int = 8_000): ByteArray {
    val dataBytes = seconds * sampleRate * 2
    return ByteBuffer.allocate(44 + dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        .put("RIFF".toByteArray()).putInt(36 + dataBytes).put("WAVE".toByteArray())
        .put("fmt ".toByteArray()).putInt(16).putShort(1.toShort()).putShort(1.toShort()).putInt(sampleRate).putInt(sampleRate * 2).putShort(2.toShort()).putShort(16.toShort())
        .put("data".toByteArray()).putInt(dataBytes)
        .array()
}
