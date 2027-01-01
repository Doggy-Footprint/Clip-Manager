package com.doggy.clip_manager.feature.videoplayer

import android.app.RemoteAction
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Looper
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "w1280dp-h800dp-160dpi",
    shadows = [ShadowTrackPlayer::class, ShadowPictureInPictureActivity::class],
)
class PlayerPictureInPictureTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val playerViewModel = PlayerFixture().viewModel()
    private val metadataViewModel = PlayerFixture().metadataViewModel()
    private var path by mutableStateOf<String?>(null)
    private var fullscreen by mutableStateOf(false)
    private val system: ShadowPictureInPictureActivity get() = Shadow.extract(rule.activity)

    @Before
    fun resetNativePlayer() {
        ShadowTrackPlayer.reset()
        ShadowTrackPlayer.videoWidth = 1920
        ShadowTrackPlayer.videoHeight = 1080
    }

    private fun showPlaying(deviceHasPictureInPicture: Boolean = true, allowPictureInPicture: Boolean = true) {
        shadowOf(rule.activity.packageManager).setSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE, deviceHasPictureInPicture)
        shadowOf(rule.activity.application).grantPermissions(appReceiverPermission())
        path = temp.newFile("clip.mp4").path
        rule.setContent {
            ClipTheme(dynamicColor = false) {
                PlayerPane(
                    path = path,
                    isFullscreen = fullscreen,
                    onToggleFullscreen = { fullscreen = !fullscreen },
                    onClose = { path = null },
                    allowPictureInPicture = allowPictureInPicture,
                    viewModel = playerViewModel,
                    metadataViewModel = metadataViewModel,
                )
            }
        }
        rule.waitRunningMain(5_000) { ShadowTrackPlayer.playing }
        rule.onNode(desc(Desc.PAUSE)).assertExists()
    }

    private fun appReceiverPermission(): String = "${rule.activity.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"

    private fun systemSwitchesPictureInPicture(active: Boolean) {
        rule.activity.onPictureInPictureModeChanged(active, Configuration(rule.activity.resources.configuration))
        rule.waitForIdle()
    }

    private fun leaveTheApp() {
        InstrumentationRegistry.getInstrumentation().callActivityOnUserLeaving(rule.activity)
        rule.waitForIdle()
    }

    private fun tap(description: String) {
        rule.onNode(desc(description)).performClick()
        rule.waitForIdle()
    }

    private fun actions(): List<RemoteAction> = checkNotNull(system.params).actions

    private fun toggleAction(): RemoteAction = actions()[1]

    private fun toggleIconName(): String = rule.activity.resources.getResourceEntryName(toggleAction().icon.resId)

    private fun pressToggleInThePictureInPictureWindow() = press(toggleAction())

    private fun press(action: RemoteAction) {
        action.actionIntent.send()
        shadowOf(Looper.getMainLooper()).idle()
        rule.waitForIdle()
    }

    private fun subtitleShown(): Boolean =
        rule.onAllNodesWithText("내장 자막 3", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun aDeviceWithoutPictureInPicture_getsNoButtonAndNoAutoEnter() {
        showPlaying(deviceHasPictureInPicture = false)

        rule.onNode(desc(Desc.PICTURE_IN_PICTURE)).assertDoesNotExist()
        assertNull(system.params)
    }

    @Test
    fun aHostThatKeepsThePlayerOutOfPictureInPicture_getsNoButtonAndNoAutoEnter() {
        showPlaying(allowPictureInPicture = false)

        rule.onNode(desc(Desc.PICTURE_IN_PICTURE)).assertDoesNotExist()
        assertNull(system.params)
    }

    @Test
    fun tappingPictureInPicture_entersWithTheVideoAspectRatio() {
        showPlaying()

        tap(Desc.PICTURE_IN_PICTURE)

        assertEquals(16f / 9f, checkNotNull(system.entered.single().aspectRatio).toFloat(), 0.001f)
    }

    @Test
    fun anUltraWideVideo_entersAtTheWidestAspectThePlatformAllows() {
        ShadowTrackPlayer.videoWidth = 3840
        showPlaying()

        tap(Desc.PICTURE_IN_PICTURE)

        assertEquals(Rational(239, 100), system.entered.single().aspectRatio)
    }

    @Test
    fun inPictureInPicture_onlyTheVideoAndItsSubtitlesShow_andExpandingRestoresTheLayout() {
        showPlaying()
        rule.waitRunningMain(5_000) { subtitleShown() }

        systemSwitchesPictureInPicture(true)

        assertTrue("the host kept its tab rail and side layer around the PiP video", fullscreen)
        listOf(Desc.PAUSE, Desc.REWIND, Desc.MORE, Desc.PICTURE_IN_PICTURE).forEach { rule.onNode(desc(it)).assertDoesNotExist() }
        rule.onNodeWithText("clip.mp4").assertDoesNotExist()
        assertTrue("the subtitle left the PiP window", subtitleShown())
        assertTrue("PiP stopped the video", ShadowTrackPlayer.playing)

        systemSwitchesPictureInPicture(false)

        assertFalse("expanding left the host in fullscreen", fullscreen)
        rule.onNode(desc(Desc.PICTURE_IN_PICTURE)).assertExists()
        assertTrue(ShadowTrackPlayer.playing)
    }

    @Test
    fun aFullscreenVideo_staysFullscreenAfterPictureInPicture() {
        fullscreen = true
        showPlaying()

        systemSwitchesPictureInPicture(true)
        systemSwitchesPictureInPicture(false)

        assertTrue(fullscreen)
    }

    @Test
    fun autoEnter_isOnOnlyWhilePlaying_andOffOnceThePlayerCloses() {
        showPlaying()
        assertTrue("playing", checkNotNull(system.params).isAutoEnterEnabled)

        tap(Desc.PAUSE)
        assertFalse("paused", checkNotNull(system.params).isAutoEnterEnabled)

        tap(Desc.PLAY)
        assertTrue("playing again", checkNotNull(system.params).isAutoEnterEnabled)

        path = null
        rule.waitForIdle()
        assertFalse("player closed", checkNotNull(system.params).isAutoEnterEnabled)
        assertTrue(checkNotNull(system.params).actions.isEmpty())
    }

    @Test
    @Config(sdk = [29])
    fun beforeAndroid12_leavingTheAppEntersPictureInPictureOnlyWhilePlaying() {
        showPlaying()

        tap(Desc.PAUSE)
        leaveTheApp()
        assertTrue("a paused video went into PiP", system.entered.isEmpty())

        tap(Desc.PLAY)
        leaveTheApp()
        assertEquals(1, system.entered.size)
    }

    @Test
    fun thePictureInPictureToggle_pausesAndResumes_andShowsTheOtherIconEachTime() {
        showPlaying()
        systemSwitchesPictureInPicture(true)
        assertEquals(Desc.PAUSE, toggleAction().contentDescription)
        assertEquals("feature_video_player_pip_pause", toggleIconName())

        pressToggleInThePictureInPictureWindow()

        assertFalse(ShadowTrackPlayer.playing)
        assertEquals(Desc.PLAY, toggleAction().contentDescription)
        assertEquals("feature_video_player_pip_play", toggleIconName())

        pressToggleInThePictureInPictureWindow()

        assertTrue(ShadowTrackPlayer.playing)
        assertEquals(Desc.PAUSE, toggleAction().contentDescription)
    }

    @Test
    fun thePictureInPictureWindow_skipsTenSecondsBackAndForward_andStopsAtTheEnds() {
        ShadowTrackPlayer.durationMs = 60_000
        ShadowTrackPlayer.positionMs = 15_000
        showPlaying()
        systemSwitchesPictureInPicture(true)
        val (back, _, forward) = actions()
        assertEquals(listOf("10초 뒤로", "10초 앞으로"), listOf(back, forward).map { it.contentDescription })

        press(back)
        assertEquals(5_000L, ShadowTrackPlayer.positionMs)
        press(back)
        assertEquals(0L, ShadowTrackPlayer.positionMs)
        ShadowTrackPlayer.positionMs = 45_000
        press(forward)
        assertEquals(55_000L, ShadowTrackPlayer.positionMs)
        press(forward)
        assertEquals(60_000L, ShadowTrackPlayer.positionMs)

        assertTrue("skipping stopped the video", ShadowTrackPlayer.playing)
    }
}
