package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import com.doggy.clip_manager.feature.videoplayer.engine.GifClip
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private const val CHANGE_COVER = "썸네일 바꾸기"
private const val PREVIEW = "썸네일 미리보기"

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi", shadows = [ShadowTrackPlayer::class])
class PlayerCoverTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val player by lazy { ShownPlayer(rule) }
    private val fixture get() = player.fixture
    private lateinit var first: File
    private lateinit var second: File

    @Before
    fun prepareTwoVideos() {
        ShadowTrackPlayer.reset()
        ShadowTrackPlayer.positionMs = 0
        first = temp.newFile("part1.mp4")
        second = temp.newFile("part2.mp4")
        ShadowTrackPlayer.durationsMs[first.name] = 20_000
        ShadowTrackPlayer.durationsMs[second.name] = 30_000
    }

    private fun coverPath(video: File): String? = runBlocking { fixture.fileInfo.observe(fixture.fingerprintOf(video)).first().coverPath }

    @Test
    fun theFrameOnScreen_becomesTheCover_andPlaybackGoesOn() {
        fixture.identify(first)
        player.show(first)
        ShadowTrackPlayer.positionMs = 9_000

        player.chooseInMenu(CHANGE_COVER)
        player.await { player.shows("지금 장면") }
        assertFalse(ShadowTrackPlayer.playing)
        assertTrue(player.shows("0:09"))
        player.press("지금 장면")
        player.await { player.shows(PREVIEW) && player.shows("적용") }
        player.press("적용")
        player.await { !player.shows(PREVIEW) }

        assertEquals(listOf<Any>(FakeExporter.Frame(first, 9_000, maxSide = 1_280)), fixture.exporter.calls)
        assertNotNull(coverPath(first))
        assertTrue(ShadowTrackPlayer.playing)
    }

    @Test
    fun insideAMergedGroup_theCoverIsMadeFromTheShownPartAtItsOwnTime() {
        runBlocking { fixture.merge(first, second) }
        player.show(first)
        player.await { player.lengthMs == 50_000L }
        player.seekTo(32_000)
        player.awaitPlaying(second)

        player.chooseInMenu(CHANGE_COVER)
        player.await { player.shows("3초 GIF") }
        player.press("3초 GIF")
        player.await { player.shows("적용") }
        player.press("적용")
        player.await { !player.shows(PREVIEW) }

        assertEquals(listOf<Any>(FakeExporter.Gif(second, GifClip(12_000, 15_000, 320))), fixture.exporter.calls)
        assertNull(coverPath(first))
        assertNotNull(coverPath(second))
    }

    @Test
    fun theRepeatedRange_isOfferedOnlyWhenOneIsSet() {
        fixture.identify(first)
        player.show(first)
        player.chooseInMenu(CHANGE_COVER)
        player.await { player.shows("5초 GIF") }
        assertFalse(player.shows("반복 구간 GIF"))
        player.press("취소")

        player.chooseInMenu("구간 반복")
        player.seekTo(2_000)
        player.press("A 시작점")
        player.seekTo(6_000)
        player.press("B 끝점")
        player.chooseInMenu(CHANGE_COVER)
        player.await { player.shows("반복 구간 GIF") }
        player.press("반복 구간 GIF")
        player.await { player.shows("적용") }

        assertEquals(listOf<Any>(FakeExporter.Gif(first, GifClip(2_000, 6_000, 320))), fixture.exporter.calls)
    }

    @Test
    fun leavingTheDialogOfAPausedVideo_keepsItPaused() {
        fixture.identify(first)
        player.show(first)
        player.tap(Desc.PAUSE)
        player.chooseInMenu(CHANGE_COVER)
        player.await { player.shows("지금 장면") }

        player.press("취소")

        assertFalse(player.shows("지금 장면"))
        assertFalse(ShadowTrackPlayer.playing)
        assertEquals(emptyList<Any>(), fixture.exporter.calls)
    }

    @Test
    fun aVideoThatCannotBeIdentified_hasNoCoverRow() {
        player.show(first)

        player.tap(Desc.MORE)

        assertTrue(player.shows("재생 속도"))
        assertFalse(player.shows(CHANGE_COVER))
    }

    @Test
    fun savingTheSound_usesTheShownFileAndTheChosenAudioTrack() {
        val saves = mutableListOf<Pair<File, Int?>>()
        player.onSaveSound = { file, audioStream -> saves += file to audioStream }
        ShadowTrackPlayer.audioTrack = 2
        player.show(first)

        player.chooseInMenu("MP3로 저장")

        assertEquals(listOf<Pair<File, Int?>>(first to 2), saves)
        assertTrue(ShadowTrackPlayer.playing)
    }
}
