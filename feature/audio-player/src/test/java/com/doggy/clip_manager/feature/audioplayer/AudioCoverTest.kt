package com.doggy.clip_manager.feature.audioplayer

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-160dpi")
class AudioCoverTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val lesson = audio("lesson.mp3")
    private val bed = AudioTestBed()
    private val player = FakePlayer()
    private var playback: AudioPlayback? = null

    @After
    fun end() {
        playback?.close()
    }

    private fun show() {
        playback = rule.setScreen(FakeNavigator(lesson), player, bed)
        rule.waitForIdle()
    }

    private fun pick(file: File) {
        rule.onNodeWithContentDescription("표지").performClick()
        val picking = checkNotNull(shadowOf(rule.activity).nextStartedActivityForResult)
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, picking.intent.action)
        val uri = Uri.parse("content://documents/${file.name}")
        shadowOf(appContext.contentResolver).registerInputStreamSupplier(uri) { file.inputStream() }
        rule.runOnUiThread { shadowOf(rule.activity).receiveResult(picking.intent, Activity.RESULT_OK, Intent().setData(uri)) }
    }

    private fun waitFor(description: String) =
        rule.waitRunningMain(5_000) { rule.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun aPickedImage_becomesTheCoverHereAndInTheNotification() {
        bed.identified(lesson)
        show()

        pick(fileOf("red.png", picture(Color.RED)))

        waitFor("앨범 아트")
        assertNotNull(player.mediaMetadata.artworkUri)
    }

    @Test
    fun severalPictures_takeTurnsWhilePlaying() {
        bed.identified(lesson)
        show()
        pick(zipOf("two.zip", "1.png" to picture(Color.RED), "2.png" to picture(Color.BLUE)))
        waitFor("앨범 아트 1/2")

        rule.mainClock.advanceTimeBy(COVER_SHOWN_MS)
        waitFor("앨범 아트 2/2")
        rule.mainClock.advanceTimeBy(COVER_SHOWN_MS)

        waitFor("앨범 아트 1/2")
    }

    @Test
    fun severalPictures_stayStillWhilePaused() {
        bed.identified(lesson)
        show()
        pick(zipOf("two.zip", "1.png" to picture(Color.RED), "2.png" to picture(Color.BLUE)))
        waitFor("앨범 아트 1/2")
        rule.runOnIdle { player.pause() }
        rule.waitForIdle()

        rule.mainClock.advanceTimeBy(COVER_SHOWN_MS * 3)
        rule.waitForIdle()

        rule.onNodeWithContentDescription("앨범 아트 1/2").assertExists()
    }

    @Test
    fun clearingTheCover_bringsBackTheMusicIcon() {
        bed.identified(lesson)
        show()
        pick(fileOf("red.png", picture(Color.RED)))
        waitFor("앨범 아트")

        rule.onNodeWithContentDescription("표지").performClick()
        rule.onNodeWithText("표지 지우기").performClick()

        rule.waitRunningMain(5_000) { rule.onAllNodesWithContentDescription("앨범 아트").fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun aFileWithoutPictures_saysSo() {
        bed.identified(lesson)
        show()

        pick(fileOf("text.png", "text".toByteArray()))

        rule.waitRunningMain(5_000) { ShadowToast.getTextOfLatestToast() == "표지로 쓸 이미지가 없습니다" }
    }

    @Test
    fun aFileWithoutAnIdentity_cannotGetACover() {
        show()

        rule.onNodeWithContentDescription("표지").assertIsNotEnabled()
    }
}
