package com.doggy.clip_manager.feature.imageviewer

import android.media.ExifInterface
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SlideshowTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val fixture = ImageViewerFixture()

    private val navigator = fixture.navigator

    private fun pictures(vararg names: String): List<OpenRequest.File> = names.map { pngFile(temp.root, it, 300, 200) }

    private fun show(request: OpenRequest.File, queue: List<OpenRequest>) {
        navigator.open(request, queue)
        composeTestRule.setContent { fixture.Viewer() }
        composeTestRule.waitUntilAtLeastOneExists(hasContentDescription(request.source.name), 5_000)
    }

    private fun play() {
        composeTestRule.onNodeWithContentDescription(PLAY).performClick()
        composeTestRule.waitForIdle()
    }

    private fun pass(millis: Long) {
        composeTestRule.mainClock.advanceTimeBy(millis)
        composeTestRule.waitForIdle()
    }

    private fun touch() {
        composeTestRule.onNodeWithContentDescription(STOP).performTouchInput { down(center) }
        composeTestRule.waitForIdle()
    }

    private fun goBack() {
        composeTestRule.runOnUiThread { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()
    }

    private fun shownName(): String = (navigator.openState.overlay as OpenRequest.File).source.name

    private fun assertRunning() {
        assertTrue("fullscreen", navigator.isFullscreen)
        assertTrue("screen kept on", composeTestRule.activity.window.decorView.keepsScreenOn())
        composeTestRule.onNodeWithContentDescription(CLOSE).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription(ROTATE).assertDoesNotExist()
    }

    private fun assertStoppedOn(name: String) {
        assertEquals(name, shownName())
        assertFalse("fullscreen", navigator.isFullscreen)
        assertFalse("screen kept on", composeTestRule.activity.window.decorView.keepsScreenOn())
        composeTestRule.waitUntilAtLeastOneExists(hasText(name), 5_000)
        composeTestRule.onNodeWithContentDescription(CLOSE).assertExists()
        composeTestRule.onNodeWithContentDescription(STOP).assertDoesNotExist()
        pass(SLIDE_MILLIS * 2)
        assertEquals(name, shownName())
        assertEquals("closed", 0, navigator.closed)
    }

    private fun View.keepsScreenOn(): Boolean = keepScreenOn || (this is ViewGroup && (0 until childCount).any { getChildAt(it).keepsScreenOn() })

    @Test
    fun aSinglePhoto_offersNoSlideshow() {
        val (only) = pictures("a.png")
        show(only, listOf(only))

        composeTestRule.onNodeWithContentDescription(PLAY).assertDoesNotExist()
    }

    @Test
    fun theShow_movesOnEveryFiveSeconds_andEndsOnTheLastPhoto() {
        val queue = pictures("a.png", "b.png", "c.png")
        show(queue[0], queue)

        play()
        assertRunning()
        pass(SLIDE_MILLIS - 500)
        assertEquals("a.png", shownName())
        pass(ARRIVAL_MILLIS)
        assertEquals("b.png", shownName())
        assertRunning()
        pass(SLIDE_MILLIS)
        assertEquals("c.png", shownName())
        assertRunning()
        pass(SLIDE_MILLIS)

        assertStoppedOn("c.png")
    }

    @Test
    fun aTouch_stopsTheShow_andLeavesThePhotoOpen() {
        val queue = pictures("a.png", "b.png", "c.png")
        show(queue[0], queue)
        play()
        pass(SLIDE_MILLIS + ARRIVAL_MILLIS)

        touch()

        assertStoppedOn("b.png")
    }

    @Test
    fun aTouchWhileThePhotosSlide_leavesOnePhotoInPlace() {
        val queue = pictures("a.png", "b.png")
        show(queue[0], queue)
        play()
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.mainClock.advanceTimeBy(SLIDE_MILLIS + 100)
        composeTestRule.onNodeWithContentDescription(STOP).performTouchInput { down(center) }
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()

        val name = shownName()
        assertEquals(0f, composeTestRule.onNodeWithContentDescription(name).fetchSemanticsNode().positionInRoot.x, 0.5f)
        assertStoppedOn(name)
    }

    @Test
    fun back_stopsTheShow_andTheNextBackClosesThePhoto() {
        val queue = pictures("a.png", "b.png")
        show(queue[0], queue)
        play()

        goBack()
        assertStoppedOn("a.png")

        goBack()
        assertEquals(1, navigator.closed)
    }

    @Test
    fun anUnreadablePhoto_showsItsMessage_andTheShowMovesOn() {
        val (a, c) = pictures("a.png", "c.png")
        val broken = OpenRequest.File(FileOperationSource.Local(File(temp.root, "b.png").apply { writeText("not a picture") }))
        show(a, listOf(a, broken, c))

        play()
        pass(SLIDE_MILLIS + ARRIVAL_MILLIS)
        assertEquals("b.png", shownName())
        composeTestRule.waitUntilAtLeastOneExists(hasText("이미지를 열 수 없습니다", substring = true), 5_000)
        assertRunning()
        pass(SLIDE_MILLIS)

        assertEquals("c.png", shownName())
    }

    @Test
    fun aShowStartedOnTheLastPhoto_beginsAtTheFirst() {
        val queue = pictures("a.png", "b.png", "c.png")
        show(queue[2], queue)

        play()

        assertEquals("a.png", shownName())
        assertRunning()
        pass(SLIDE_MILLIS + ARRIVAL_MILLIS)
        assertEquals("b.png", shownName())
    }

    @Test
    fun theShow_goesOnWhenTheScreenIsRecreated() {
        val queue = pictures("a.png", "b.png")
        navigator.open(queue[0], queue)
        val recreation = StateRestorationTester(composeTestRule)
        recreation.setContent { fixture.Viewer() }
        composeTestRule.waitUntilAtLeastOneExists(hasContentDescription("a.png"), 5_000)
        play()

        recreation.emulateSavedInstanceStateRestore()

        assertRunning()
        pass(SLIDE_MILLIS + ARRIVAL_MILLIS)
        assertEquals("b.png", shownName())
    }

    @Test
    fun whenSomethingElseIsOpenedDuringTheShow_theAppLeavesFullscreen() {
        val queue = pictures("a.png", "b.png")
        show(queue[0], queue)
        play()

        composeTestRule.runOnUiThread { navigator.openState = navigator.openState.closeOverlay() }
        composeTestRule.waitForIdle()

        assertFalse(navigator.isFullscreen)
    }

    @Test
    fun aTurnThatIsNotSaved_isOfferedForSavingOnlyOutsideTheShow() {
        val queue = listOf("a.jpg", "b.jpg").map { name ->
            val file = File(temp.root, name).apply { writeBytes(cameraPhoto(ExifInterface.ORIENTATION_NORMAL)) }
            fixture.readable(file.path, "print of $name")
            OpenRequest.File(FileOperationSource.Local(file))
        }
        show(queue[0], queue)
        composeTestRule.onNodeWithContentDescription(ROTATE).performClick()
        composeTestRule.waitUntilAtLeastOneExists(hasText(SAVE), 5_000)

        play()
        composeTestRule.onNodeWithText(SAVE).assertDoesNotExist()

        touch()
        composeTestRule.onNodeWithText(SAVE).assertExists()
    }

    private companion object {
        const val SAVE = "회전 저장"
        const val PLAY = "슬라이드쇼"
        const val STOP = "슬라이드쇼 멈추기"
        const val CLOSE = "뒤로"
        const val ROTATE = "회전"
        const val ARRIVAL_MILLIS = 1_500L
    }
}
