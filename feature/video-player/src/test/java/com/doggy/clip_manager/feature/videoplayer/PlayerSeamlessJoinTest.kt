package com.doggy.clip_manager.feature.videoplayer

import android.graphics.SurfaceTexture
import android.os.Looper
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import androidx.activity.ComponentActivity
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.core.view.allViews
import com.doggy.clip_manager.core.model.RecentPlayback
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.Duration
import java.util.concurrent.CountDownLatch

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi", shadows = [ShadowTrackPlayer::class])
class PlayerSeamlessJoinTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val player by lazy { ShownPlayer(rule) }
    private val fixture get() = player.fixture
    private lateinit var wide: File
    private lateinit var tall: File
    private lateinit var last: File

    @Before
    fun prepareThreeParts() {
        ShadowTrackPlayer.reset()
        ShadowTrackPlayer.positionMs = 0
        wide = video("wide.mp4", 20_000, width = 1280, height = 720)
        tall = video("tall.mp4", 20_000, width = 720, height = 1280)
        last = video("last.mp4", 30_000, width = 1280, height = 720)
    }

    private fun video(name: String, durationMs: Long, width: Int, height: Int): File {
        ShadowTrackPlayer.durationsMs[name] = durationMs
        ShadowTrackPlayer.sizes[name] = width to height
        return temp.newFile(name)
    }

    private fun showGroup(): Long {
        val group = runBlocking { fixture.merge(wide, tall, last) }
        player.show(wide)
        player.await { player.lengthMs == 70_000L }
        pictureView().appear()
        ShadowTrackPlayer.calls.clear()
        return group
    }

    private fun pictureViews(): List<View> =
        rule.activity.window.decorView.allViews.filter { it is SurfaceView || it is TextureView }.toList()

    private fun pictureView(): View = pictureViews().single()

    private fun View.appear() = rule.runOnUiThread {
        val texture = SurfaceTexture(0)
        when (this) {
            is SurfaceView -> callbacks().forEach { it.surfaceCreated(HolderOf(this, Surface(texture))) }
            is TextureView -> surfaceTextureListener?.onSurfaceTextureAvailable(texture, width, height)
        }
    }

    private fun View.disappear() = rule.runOnUiThread {
        (this as SurfaceView).callbacks().forEach { it.surfaceDestroyed(holder) }
    }

    private fun SurfaceView.callbacks(): List<SurfaceHolder.Callback> = shadowOf(this).fakeSurfaceHolder.callbacks.toList()

    private class HolderOf(view: SurfaceView, private val shown: Surface) : SurfaceHolder by view.holder {
        override fun getSurface(): Surface = shown
    }

    private fun playTo(positionMs: Long) {
        ShadowTrackPlayer.positionMs = positionMs
        player.await { player.positionMs % 20_000 == positionMs }
    }

    private fun letThePictureArrive() {
        ShadowTrackPlayer.pictureIsLate = false
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        rule.waitForIdle()
    }

    private fun saved(video: File): RecentPlayback? = runBlocking { fixture.recents.latest(video.path, fixture.fingerprintOf(video)) }

    @Test
    fun whenAPartEnds_theOpenedNextPartDrawsInTheSameView_afterThePartBeforeLetGoOfIt() {
        showGroup()
        val view = pictureView()

        playTo(15_000)
        player.await { ShadowTrackPlayer.calls.isNotEmpty() }
        assertEquals(listOf("open tall.mp4"), ShadowTrackPlayer.calls.toList())
        player.playToTheEnd()
        player.awaitPlaying(tall)

        assertEquals(listOf("open tall.mp4", "release wide.mp4", "draw tall.mp4", "play tall.mp4"), ShadowTrackPlayer.calls.toList())
        assertSame(view, pictureView())
    }

    @Test
    fun seekingIntoAnotherPart_keepsTheViewAndThePictureUntilTheOtherPartCanDraw() {
        showGroup()
        val view = pictureView()

        player.seekTo(45_000)
        player.awaitPlaying(last)

        assertEquals(listOf("open last.mp4", "release wide.mp4", "draw last.mp4", "play last.mp4"), ShadowTrackPlayer.calls.toList())
        assertSame(view, pictureView())
    }

    @Test
    fun theFrameKeepsItsShape_untilTheFirstPictureOfTheNextPartArrives() {
        showGroup()
        assertEquals(1280 to 720, pictureView().run { width to height })
        ShadowTrackPlayer.pictureIsLate = true

        player.playToTheEnd()
        player.awaitPlaying(tall)
        rule.waitForIdle()
        assertEquals(1280 to 720, pictureView().run { width to height })

        letThePictureArrive()
        assertEquals(450 to 800, pictureView().run { width to height })
    }

    @Test
    fun aPictureThatNeverArrives_doesNotKeepTheOldShapeForever() {
        showGroup()
        ShadowTrackPlayer.pictureIsLate = true
        player.playToTheEnd()
        player.awaitPlaying(tall)

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))
        rule.waitForIdle()

        assertEquals(450 to 800, pictureView().run { width to height })
    }

    @Test
    fun theNextPart_isOpenedOnlyNearTheEnd_andChangesNothingUntilItPlays() {
        showGroup()

        playTo(9_000)
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        assertEquals(listOf(wide.name), ShadowTrackPlayer.openFiles)

        playTo(15_000)
        player.await { ShadowTrackPlayer.openFiles.size == 2 }
        assertEquals(listOf(wide.name, tall.name), ShadowTrackPlayer.openFiles)
        assertEquals(wide.name, player.shownName)
        assertEquals(wide.name, ShadowTrackPlayer.playingFile)
        assertTrue(player.shows("1/3"))

        player.navigator.closeVideo()
        rule.waitForIdle()
        assertEquals(15_000L, saved(wide)?.lastPositionMs)
        assertNull(saved(tall))
        assertEquals(emptyList<String>(), ShadowTrackPlayer.openFiles)
    }

    @Test
    fun aSingleVideo_neverOpensASecondPlayer() {
        player.show(wide)
        playTo(19_900)
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()

        assertEquals(1, ShadowTrackPlayer.calls.count { it.startsWith("open") })
        assertEquals(listOf(wide.name), ShadowTrackPlayer.openFiles)
    }

    @Test
    fun seekingAwayFromTheEnd_releasesTheUnusedNextPart_andTheEndStillLeadsThere() {
        showGroup()
        playTo(15_000)
        player.await { ShadowTrackPlayer.openFiles.size == 2 }

        player.seekTo(2_000)
        player.await { ShadowTrackPlayer.openFiles == listOf(wide.name) }

        player.playToTheEnd()
        player.awaitPlaying(tall)
        assertEquals(listOf(tall.name), ShadowTrackPlayer.openFiles)
    }

    @Test
    fun reachingTheEndWhileTheNextPartIsStillOpening_waitsForIt_andOpensItOnce() {
        showGroup()
        val opening = CountDownLatch(1)
        ShadowTrackPlayer.slowOpening = opening
        playTo(15_000)
        player.playToTheEnd()
        player.await { !ShadowTrackPlayer.playing }
        assertEquals(wide.name, player.shownName)

        opening.countDown()
        player.awaitPlaying(tall)

        assertEquals(listOf("open tall.mp4", "release wide.mp4", "draw tall.mp4", "play tall.mp4"), ShadowTrackPlayer.calls.toList())
    }

    @Test
    fun goingBackWhileTheNextPartIsStillOpening_playsOnInThisPart_andReleasesTheOther() {
        showGroup()
        val opening = CountDownLatch(1)
        ShadowTrackPlayer.slowOpening = opening
        playTo(15_000)
        player.playToTheEnd()
        player.await { !ShadowTrackPlayer.playing }

        player.seekTo(2_000)
        assertTrue(ShadowTrackPlayer.playing)
        opening.countDown()
        player.await { "release tall.mp4" in ShadowTrackPlayer.calls }

        assertEquals(listOf(wide.name), ShadowTrackPlayer.openFiles)
        assertEquals(wide.name, player.shownName)
        assertEquals(2_000L, player.positionMs)
        assertTrue(ShadowTrackPlayer.playing)
    }

    @Test
    fun closingWhileTheNextPartIsStillOpening_releasesIt() {
        showGroup()
        val opening = CountDownLatch(1)
        ShadowTrackPlayer.slowOpening = opening
        playTo(15_000)
        rule.mainClock.advanceTimeBy(1_000)

        player.navigator.closeVideo()
        rule.waitForIdle()
        opening.countDown()

        player.await { "release tall.mp4" in ShadowTrackPlayer.calls }
        assertEquals(emptyList<String>(), ShadowTrackPlayer.openFiles)
    }

    @Test
    fun splittingTheGroupNearTheEnd_releasesTheUnusedNextPart() {
        val group = showGroup()
        playTo(15_000)
        player.await { ShadowTrackPlayer.openFiles.size == 2 }

        runBlocking { fixture.groups.dissolve(group) }
        player.await { player.lengthMs == 20_000L }

        assertEquals(listOf(wide.name), ShadowTrackPlayer.openFiles)
        assertTrue(ShadowTrackPlayer.playing)
    }

    @Test
    fun repeatingARangeInsideAPart_opensNoOtherPart() {
        showGroup()
        player.chooseInMenu("구간 반복")
        player.seekTo(12_000)
        player.press("A 시작점")
        player.seekTo(19_000)
        player.press("B 끝점")

        playTo(18_000)
        player.await { ShadowTrackPlayer.openFiles == listOf(wide.name) }
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()

        assertEquals(listOf(wide.name), ShadowTrackPlayer.openFiles)
    }

    @Test
    fun repeatingARangeAcrossParts_opensThePartOfTheStartBeforeTheRangeEnds() {
        showGroup()
        player.seekTo(18_000)
        player.chooseInMenu("구간 반복")
        player.press("A 시작점")
        player.seekTo(24_000)
        player.awaitPlaying(tall)
        player.press("B 끝점")
        playTo(1_000)
        player.await { ShadowTrackPlayer.openFiles == listOf(tall.name, wide.name) }
        ShadowTrackPlayer.calls.clear()

        ShadowTrackPlayer.positionMs = 4_000
        player.awaitPlaying(wide)

        assertEquals(listOf("release tall.mp4", "draw wide.mp4", "play wide.mp4"), ShadowTrackPlayer.calls.toList())
        assertEquals(18_000L, player.positionMs)
        assertEquals(1, ShadowTrackPlayer.mostOnScreen)
    }

    @Test
    fun aNextPartThatCouldNotBeOpenedAhead_isTriedAgainWhenItsTurnComes() {
        showGroup()
        ShadowTrackPlayer.unreadable += tall.name
        playTo(15_000)
        player.await { "cannot open tall.mp4" in ShadowTrackPlayer.calls }
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        assertEquals(listOf("cannot open tall.mp4"), ShadowTrackPlayer.calls.toList())

        ShadowTrackPlayer.unreadable -= tall.name
        player.playToTheEnd()

        player.awaitPlaying(tall)
        assertEquals(70_000L, player.lengthMs)
    }

    @Test
    fun aNextPartThatStillCannotBeOpened_isSkipped() {
        showGroup()
        ShadowTrackPlayer.unreadable += tall.name
        playTo(15_000)
        player.await { "cannot open tall.mp4" in ShadowTrackPlayer.calls }

        player.playToTheEnd()

        player.awaitPlaying(last)
        assertEquals(50_000L, player.lengthMs)
        assertEquals(listOf(last.name), ShadowTrackPlayer.openFiles)
    }

    @Test
    fun pausingAtTheEndOfAPart_waitsThere_andPlayingGoesOnWithTheNextPart() {
        showGroup()
        playTo(15_000)
        player.await { ShadowTrackPlayer.openFiles.size == 2 }
        player.tap(Desc.PAUSE)
        player.playToTheEnd()
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        assertEquals(wide.name, player.shownName)
        assertFalse(ShadowTrackPlayer.playing)

        player.tap(Desc.PLAY)

        player.awaitPlaying(tall)
    }

    @Test
    fun theNextPart_playsAtTheSpeedChosenAfterItWasOpened() {
        showGroup()
        playTo(15_000)
        player.await { ShadowTrackPlayer.openFiles.size == 2 }
        player.chooseInMenu("1.5x")

        player.playToTheEnd()
        player.awaitPlaying(tall)

        assertEquals(1.5f, ShadowTrackPlayer.speedOfPlayingFile)
    }

    @Test
    fun eachPart_learnsWhichDecoderWorkedFromThePartBefore() {
        showGroup()

        player.playToTheEnd()
        player.awaitPlaying(tall)
        player.seekTo(45_000)
        player.awaitPlaying(last)

        assertEquals(mapOf(tall.name to wide.name, last.name to tall.name), ShadowTrackPlayer.decodesLike.toMap())
    }

    @Test
    fun aScreenThatGoesAwayAndComesBack_isDrawnByThePartThatPlaysNow() {
        showGroup()
        player.playToTheEnd()
        player.awaitPlaying(tall)
        ShadowTrackPlayer.calls.clear()

        pictureView().disappear()
        pictureView().appear()

        assertEquals(listOf("stop drawing tall.mp4", "draw tall.mp4"), ShadowTrackPlayer.calls.toList())
    }

    @Test
    fun aPartOpenedWhileTheScreenIsGone_drawsWhenItComesBack() {
        showGroup()
        player.tap(Desc.PAUSE)
        pictureView().disappear()

        player.seekTo(25_000)
        player.await { player.shownName == tall.name }
        assertFalse("draw tall.mp4" in ShadowTrackPlayer.calls)
        pictureView().appear()

        assertEquals("draw tall.mp4", ShadowTrackPlayer.calls.last())
        assertFalse(ShadowTrackPlayer.playing)
    }

    @Test
    fun aTurnedPart_coversTheOldPictureOnlyWhenItsOwnArrives_andSoDoesTheUprightPartAfterIt() {
        ShadowTrackPlayer.turnedBy[tall.name] = 90
        showGroup()
        val upright = pictureView()
        ShadowTrackPlayer.pictureIsLate = true

        player.playToTheEnd()
        player.awaitPlaying(tall)
        rule.waitForIdle()
        assertEquals(2, pictureViews().size)
        assertSame(upright, pictureViews().first())
        val turned = pictureViews().last() as TextureView
        turned.appear()
        letThePictureArrive()
        assertSame(turned, pictureView())

        ShadowTrackPlayer.pictureIsLate = true
        player.playToTheEnd()
        player.awaitPlaying(last)
        rule.waitForIdle()
        assertEquals(2, pictureViews().size)
        assertTrue(turned in pictureViews())
        pictureViews().first { it is SurfaceView }.appear()
        letThePictureArrive()

        assertTrue(pictureView() is SurfaceView)
        assertEquals(1, ShadowTrackPlayer.mostOnScreen)
    }
}
