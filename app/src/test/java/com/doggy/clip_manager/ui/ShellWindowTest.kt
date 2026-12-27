package com.doggy.clip_manager.ui

import android.Manifest
import android.app.Application
import android.os.Build
import android.os.Environment
import android.view.View
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.MainActivity
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.io.File
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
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
import org.robolectric.shadows.ShadowEnvironment

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    application = HiltTestApplication::class,
    sdk = [29],
    qualifiers = "w411dp-h891dp-port-mdpi",
    shadows = [ShadowNativePlayer::class],
)
@OptIn(ExperimentalTestApi::class)
class ShellWindowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val storage = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.MANAGE_EXTERNAL_STORAGE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ShadowEnvironment.addExternalDir("emulated")
            val root = Environment.getExternalStorageDirectory()
            File(root, ALBUM).mkdirs()
            val moreThanTheScreenShows = List(12) { "$ALBUM/track_$it.mp3" }
            (listOf(SONG, "$ALBUM/$SONG_IN_ALBUM") + moreThanTheScreenShows).forEach { File(root, it).writeBytes(ByteArray(1)) }
        }
    }

    @get:Rule(order = 2)
    val compose = createEmptyComposeRule(effectContext = StandardTestDispatcher())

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
    fun unfolding_keepsTheActivityAndItsOpenPlayer_andMovesTheViewerBesideTheFiles() {
        openSongAtFastSpeed()
        val folded = activity.get()
        assertEquals(Placement.BELOW_FILES, viewerPlacement())

        resize(UNFOLDED)

        assertSame(folded, activity.get())
        assertEquals(Placement.BESIDE_FILES, viewerPlacement())
        compose.onNode(hasContentDescription(SPEED) and hasText(FAST)).assertIsDisplayed()
    }

    @Test
    @Config(sdk = [35], qualifiers = UNFOLDED)
    fun keyboardOverTheUnfoldedScreen_keepsTheWideLayoutAndTheSearchField() {
        waitForRow(SONG)
        compose.onNodeWithContentDescription(SEARCH).performClick()
        compose.waitForIdle()

        showKeyboard(heightDp = 400)

        compose.onNodeWithContentDescription(SEARCH_CLOSE).assertIsDisplayed()
        compose.onNode(hasText(FILES) and isSelectable()).assertIsDisplayed()
    }

    @Test
    @Config(sdk = [35], qualifiers = UNFOLDED)
    fun theFilesFillTheWindow_andMakeRoomOnlyWhileAFileIsOpen() {
        waitForRow(SONG)
        val nothingOpen = listWidth(SONG)

        compose.onNode(row(SONG)).performClick()
        compose.waitRunningMain(TIMEOUT_MS) { compose.onAllNodes(hasContentDescription(CLOSE)).fetchSemanticsNodes().isNotEmpty() }
        val open = listWidth(SONG)
        compose.onNodeWithContentDescription(CLOSE).performClick()
        compose.waitForIdle()

        assertTrue("the list is $nothingOpen wide", nothingOpen > SIDE_COLUMN)
        assertTrue("the list is $open wide beside the open file", open <= SIDE_COLUMN)
        assertEquals(nothingOpen, listWidth(SONG))
    }

    @Test
    fun onAPhone_theFilesFillTheWindow_andTheTabsAreNamed() {
        waitForRow(SONG)
        val list = compose.onNode(hasScrollAction() and hasAnyDescendant(hasText(SONG))).getUnclippedBoundsInRoot()

        assertTrue("the list ends at ${list.bottom}", list.bottom > 800.dp)
        compose.onNode(hasText(FILES) and isSelectable()).assertIsDisplayed()
    }

    @Test
    fun turningThePhoneOnItsSideAndBack_keepsShowingTheFilesOfAFolder() {
        openSongInAlbum()

        resize(ON_ITS_SIDE)
        val onItsSide = rowWidth(SONG_IN_ALBUM)
        resize(UPRIGHT)
        val upright = rowWidth(SONG_IN_ALBUM)

        assertTrue("the row is $onItsSide wide in a column of $THIN_COLUMN", onItsSide <= THIN_COLUMN)
        assertTrue("the row is $upright wide on an upright phone", upright > THIN_COLUMN * 2)
    }

    @Test
    fun turningThePhoneOnItsSide_resizedAgainBeforeTheNextFrame_keepsTheFileOpen() {
        openSongInAlbum()
        compose.waitForIdle()

        compose.runOnUiThread {
            measureTheWindow(widthDp = 891, heightDp = 411)
            measureTheWindow(widthDp = 891, heightDp = 387)
        }
        compose.waitForIdle()

        compose.onNodeWithContentDescription(CLOSE).assertIsDisplayed()
    }

    private fun measureTheWindow(widthDp: Int, heightDp: Int) {
        val decor = activity.get().window.decorView
        val density = decor.resources.displayMetrics.density
        fun exactly(dp: Int) = View.MeasureSpec.makeMeasureSpec((dp * density).toInt(), View.MeasureSpec.EXACTLY)
        decor.requestLayout()
        decor.measure(exactly(widthDp), exactly(heightDp))
    }

    private fun openSongInAlbum() {
        waitForRow(ALBUM)
        compose.onNode(row(ALBUM)).performClick()
        waitForRow(SONG_IN_ALBUM)
        compose.onNode(row(SONG_IN_ALBUM)).performClick()
        compose.waitRunningMain(TIMEOUT_MS) { compose.onAllNodes(hasContentDescription(CLOSE)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun resize(qualifiers: String) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        activity.configurationChange()
        compose.waitForIdle()
    }

    private fun showKeyboard(heightDp: Int) {
        val decor = activity.get().window.decorView
        val keyboard = Insets.of(0, 0, 0, (heightDp * decor.resources.displayMetrics.density).toInt())
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.ime(), keyboard)
            .setVisible(WindowInsetsCompat.Type.ime(), true)
            .build()
        compose.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(decor, insets) }
        compose.waitForIdle()
    }

    private fun openSongAtFastSpeed() {
        waitForRow(SONG)
        compose.onNode(row(SONG)).performClick()
        compose.waitRunningMain(TIMEOUT_MS) { compose.onAllNodes(speedButton()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(speedButton()).performClick()
        compose.onNodeWithText(FAST).performClick()
        compose.waitForIdle()
        compose.onNode(speedButton() and hasText(FAST)).assertIsDisplayed()
    }

    private fun row(name: String): SemanticsMatcher = hasText(name) and hasClickAction() and hasAnyAncestor(hasScrollAction())

    private fun waitForRow(name: String) = compose.waitRunningMain(TIMEOUT_MS) { compose.onAllNodes(row(name)).fetchSemanticsNodes().isNotEmpty() }

    private fun listWidth(name: String): Dp =
        compose.onNode(hasScrollAction() and hasAnyDescendant(hasText(name))).assertIsDisplayed().getUnclippedBoundsInRoot().width

    private fun rowWidth(name: String): Dp = compose.onNode(row(name)).assertIsDisplayed().getUnclippedBoundsInRoot().width

    private fun speedButton(): SemanticsMatcher = hasContentDescription(SPEED)

    private fun viewerPlacement(): Placement {
        val viewerTop = compose.onNodeWithContentDescription(CLOSE).fetchSemanticsNode().positionInRoot.y
        val rootHeight = compose.onRoot().fetchSemanticsNode().size.height
        return if (viewerTop >= rootHeight / 2f) Placement.BELOW_FILES else Placement.BESIDE_FILES
    }

    private enum class Placement { BESIDE_FILES, BELOW_FILES }

    private companion object {
        const val TIMEOUT_MS = 5_000L
        const val UNFOLDED = "w900dp-h841dp-land-mdpi"
        const val UPRIGHT = "w411dp-h891dp-port-mdpi"
        const val ON_ITS_SIDE = "w891dp-h411dp-land-mdpi"
        val THIN_COLUMN = 96.dp
        val SIDE_COLUMN = 360.dp
        const val ALBUM = "album"
        const val SONG_IN_ALBUM = "track.mp3"
        const val SONG = "song.mp3"
        const val SPEED = "재생 속도"
        const val FAST = "1.5x"
        const val CLOSE = "뒤로"
        const val FILES = "파일"
        const val SEARCH = "검색"
        const val SEARCH_CLOSE = "검색 닫기"
    }
}
