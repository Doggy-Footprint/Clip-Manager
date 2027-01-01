package com.doggy.clip_manager.feature.audioplayer

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-160dpi")
class VoiceWorkScreenTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val zip = zipOf(
        "work_one.zip",
        "01_track.mp3" to "one".toByteArray(),
        "01_track.ko.srt" to srt(1 to "하나").toByteArray(),
        "01_track.ja.lrc" to "[00:01.00]いち".toByteArray(),
        "disc2/02_track.mp3" to "two".toByteArray(),
        "disc2/02_track.vtt" to "WEBVTT\n\n00:01.000 --> 00:02.000\n둘".toByteArray(),
        "disc2/03_nosub.mp3" to "three".toByteArray(),
        "art/pic_1.png" to picture(Color.RED),
        "art/pic_2.png" to "not a picture".toByteArray(),
        "art/pic_3.png" to picture(Color.BLUE),
    )
    private val work = workOf(zip)
    private val plain = audio("plain.mp3")
    private val bed = AudioTestBed()
    private val player = FakePlayer()
    private val playback = bed.playback(player)

    @After
    fun end() = playback.close()

    private fun open(request: OpenRequest.File = work, queue: List<OpenRequest.File> = listOf(plain, request)): FakeNavigator {
        val navigator = FakeNavigator(request, queue)
        rule.setContent { PlayerHost(navigator, bed.viewer(playback), MiniPlayer(playback)) }
        return navigator
    }

    private fun waitForText(text: String) = waitFor(hasText(text))

    private fun waitForDescription(text: String) = waitFor(hasContentDescription(text))

    private fun waitFor(matcher: SemanticsMatcher) = rule.waitRunningMain(5_000) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

    private fun openTrack(name: String): FakeNavigator = open().also {
        waitForText(name)
        rule.onNodeWithText(name).performClick()
        rule.waitForIdle()
    }

    @Test
    fun openingAWork_listsItsTracksAndPlaysNothing() {
        open()
        waitForText("01_track.mp3")

        rule.onNodeWithText("트랙 3개").assertExists()
        rule.onNodeWithText("자막 한국어, 일본어").assertExists()
        rule.onNodeWithText("disc2 · 자막 있음").assertExists()
        rule.onNodeWithText("disc2 · 자막 없음").assertExists()
        waitForDescription("앨범 아트")
        assertNull(playback.player)
    }

    @Test
    fun tappingATrack_playsItInAQueueOfTheTracksOnly() {
        openTrack("02_track.mp3")

        rule.onNodeWithTag(SEEK_SLIDER_TAG).assertExists()
        assertEquals("disc2/02_track.mp3", (playback.state.value?.current?.source as FileOperationSource.Archived).path)
        assertEquals(3, player.mediaItemCount)
        assertEquals(1, player.currentMediaItemIndex)
    }

    @Test
    fun aPlainFileNextToZips_movesOnToTheNextPlainFile() {
        val after = audio("z.mp3")
        val navigator = open(plain, listOf(work, plain, workOf(File("/sdcard/test/audio/other.zip")), after))
        waitForDescription("일시정지")

        rule.runOnIdle { player.finishTrack() }
        rule.waitRunningMain(5_000) { navigator.current != plain }

        assertEquals(after, navigator.current)
        assertEquals(after, playback.state.value?.current)
        assertEquals(2, player.mediaItemCount)
        rule.onNodeWithTag(SEEK_SLIDER_TAG).assertExists()
    }

    @Test
    fun goingBackFromATrack_returnsToTheListWhilePlayingOn() {
        val navigator = openTrack("01_track.mp3")

        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        waitForText("트랙 3개")

        assertEquals(work, navigator.current)
        assertTrue(player.isPlaying)
        rule.onNode(hasText("01_track.mp3") and hasText("자막 한국어, 일본어")).assertIsSelected()
        rule.onNodeWithContentDescription("닫기").assertExists()
    }

    @Test
    fun goingBackFromTheList_closesIt() {
        val navigator = open()
        waitForText("01_track.mp3")

        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()

        assertNull(navigator.openState.current)
    }

    @Test
    fun aTrackOpenedWithoutItsWork_closesOnBack() {
        val navigator = open(OpenRequest.File(FileOperationSource.Archived(zip, "01_track.mp3")))
        rule.waitForIdle()

        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()

        assertNull(navigator.openState.current)
        assertNull(playback.player)
    }

    @Test
    fun theHeartOfARow_keepsThatTrackOnly() {
        open()
        val add = hasContentDescription("02_track.mp3 즐겨찾기에 추가")
        waitFor(add and isEnabled())
        rule.onNode(add).assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp)

        rule.onNode(add).performClick()

        waitForDescription("02_track.mp3 즐겨찾기에서 빼기")
        rule.onNodeWithContentDescription("01_track.mp3 즐겨찾기에 추가").assertExists()
        val track = runBlocking { checkNotNull(bed.library.identify(FileOperationSource.Archived(zip, "disc2/02_track.mp3"))?.fingerprint) }
        assertTrue(runBlocking { bed.fileInfo.observe(track).first().favorite })
        assertNull(playback.player)
    }

    @Test
    fun theHeartInThePlayer_turnsOnAndOff() {
        openTrack("01_track.mp3")
        val add = hasContentDescription("01_track.mp3 즐겨찾기에 추가")
        waitFor(add and isEnabled())

        rule.onNode(add).performClick()
        waitForDescription("01_track.mp3 즐겨찾기에서 빼기")
        rule.onNodeWithContentDescription("01_track.mp3 즐겨찾기에서 빼기").performClick()

        waitFor(add)
    }

    @Test
    fun theSubtitleMenu_switchesTheLanguage() {
        openTrack("01_track.mp3")
        waitForText("하나")

        rule.onNodeWithContentDescription("자막 고르기").performClick()
        rule.onNodeWithText("01_track.ja.lrc").performClick()

        waitForText("いち")
        assertEquals("ja", playback.state.value?.voice?.subtitle?.language)
    }

    @Test
    fun picturesInTheZip_takeTurnsWhilePlayingAndUnreadableOnesAreSkipped() {
        openTrack("01_track.mp3")
        waitForDescription("앨범 아트 1/3")

        rule.mainClock.advanceTimeBy(COVER_SHOWN_MS)
        waitForDescription("앨범 아트 3/3")
        rule.mainClock.advanceTimeBy(COVER_SHOWN_MS)

        waitForDescription("앨범 아트 1/3")
    }

    @Test
    fun oneSubtitleOrNone_offersNoMenu() {
        openTrack("02_track.mp3")
        waitForText("둘")

        rule.onNodeWithContentDescription("자막 고르기").assertDoesNotExist()
    }

    @Test
    fun aDamagedZip_saysWhy() {
        open(workOf(fileOf("broken.zip", ByteArray(100))))

        waitForText("압축 파일이 손상되었거나 형식이 올바르지 않습니다")
    }

    @Test
    fun aZipWithoutAudio_saysSo() {
        open(workOf(zipOf("not_voice.zip", "readme.txt" to "a".toByteArray())))

        waitForText("음성 파일이 없습니다")
    }

    @Test
    fun aMissingZip_saysThatItIsGone() {
        open(workOf(File(appContext.cacheDir, "gone.zip")))

        waitForText("파일을 찾을 수 없습니다")
    }
}
