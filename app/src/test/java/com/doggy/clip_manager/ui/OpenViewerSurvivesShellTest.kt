package com.doggy.clip_manager.ui

import android.Manifest
import android.app.Application
import android.os.Environment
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
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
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
    instrumentedPackages = ["com.doggy.clip_manager.core.player"],
    shadows = [ShadowNativePlayer::class],
)
class OpenViewerSurvivesShellTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val storage = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE)
            val root = Environment.getExternalStorageDirectory().apply { mkdirs() }
            File(root, SONG).writeBytes(ByteArray(1))
        }
    }

    @get:Rule(order = 2)
    val compose = createEmptyComposeRule()

    private lateinit var activity: ActivityController<MainActivity>

    @Before
    fun launch() {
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

    private fun openSongAtFastSpeed() {
        val song = hasText(SONG) and hasClickAction() and hasAnyAncestor(hasScrollAction())
        compose.waitUntil(TIMEOUT_MS) { compose.onAllNodes(song).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(song).performClick()
        compose.waitUntil(TIMEOUT_MS) { compose.onAllNodes(speedButton()).fetchSemanticsNodes().isNotEmpty() }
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
        const val SPEED = "재생 속도"
        const val FAST = "1.5x"
        const val CLOSE = "뒤로"
        const val FILES = "파일"
        const val SETTINGS = "설정"
        const val SETTINGS_GENERAL = "일반"
    }
}
