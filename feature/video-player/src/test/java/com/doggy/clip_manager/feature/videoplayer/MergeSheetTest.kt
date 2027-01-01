package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso.pressBack
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi", shadows = [ShadowTrackPlayer::class])
class MergeSheetTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val player by lazy { ShownPlayer(rule) }
    private val fixture get() = player.fixture
    private lateinit var series: List<File>
    private lateinit var trip: File

    @Before
    fun prepareLibrary() {
        ShadowTrackPlayer.reset()
        ShadowTrackPlayer.durationMs = 10_000
        ShadowTrackPlayer.positionMs = 0
        series = listOf(1, 2, 10).map { temp.newFile("Show Episode $it.mp4") }
        trip = File(temp.newFolder("travel"), "Busan trip.mp4").apply { createNewFile() }
        (series + trip).forEach(fixture::identify)
        fixture.library += listOf(trip, series[2], series[1], series[0])
    }

    private fun openPicker() {
        player.chooseInMenu("이어서 볼 파일")
        player.await { player.shows("파일 이름 검색") }
    }

    private fun search(text: String) {
        rule.onNodeWithTag("mergeSearch").performTextReplacement(text)
        rule.waitForIdle()
    }

    private fun pick(video: File) {
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(video.name))
        player.press(video.name)
    }

    private fun groups(): List<List<String>> = runBlocking { fixture.groups.observeGroups().first().map { it.fingerprints } }

    private fun contentOf(vararg videos: File) = videos.map(fixture::fingerprintOf)

    @Test
    fun pickedVideos_playAfterThisOneInTheOrderTheyWerePicked() {
        player.show(series[0])
        openPicker()
        rule.onNodeWithText("이어서 보기").assertIsNotEnabled()

        pick(trip)
        pick(series[1])
        player.press("3개 이어서 보기")

        player.await { player.lengthMs == 30_000L }
        assertEquals(listOf(contentOf(series[0], trip, series[1])), groups())
        assertTrue(player.shows("1/3"))
        assertTrue(ShadowTrackPlayer.playing)
    }

    @Test
    fun theNextVideo_waitsUntilTheSheetIsClosed() {
        player.show(series[0], series[0], trip)
        openPicker()
        pick(series[1])

        player.playToTheEnd()
        letTimePass()

        assertTrue(player.shows("2개 이어서 보기"))
        assertEquals(series[0].name, player.shownName)

        pressBack()
        player.awaitPlaying(trip)
    }

    @Test
    fun theNextVideo_waitsUntilTheMenuIsClosed() {
        player.show(series[0], series[0], trip)
        player.tap(Desc.MORE)

        player.playToTheEnd()
        letTimePass()

        assertTrue(player.shows("이어서 볼 파일"))
        assertEquals(series[0].name, player.shownName)

        pressBack()
        player.awaitPlaying(trip)
    }

    private fun letTimePass() {
        val end = System.nanoTime() + 1_000_000_000L
        player.await { System.nanoTime() > end }
    }

    @Test
    fun search_findsNamesThatHoldEveryWord_inAnyCase() {
        player.show(series[0])
        openPicker()

        search("episode SHOW")
        assertTrue(player.shows(series[1].name))
        assertFalse(player.shows(trip.name))

        search("show 10")
        assertFalse(player.shows(series[1].name))
        assertTrue(player.shows(series[2].name))

        search("nothing like this")
        assertTrue(player.shows("추가할 동영상이 없습니다"))
    }

    @Test
    fun videosOfTheSameFolder_comeFirst_inNaturalOrder() {
        val picker = fixture.mergeViewModel()

        picker.begin(listOf(series[0]), groupId = null)

        player.await { picker.found.isNotEmpty() }
        assertEquals(listOf(series[1], series[2], trip), picker.found)
    }

    @Test
    fun anExistingGroup_opensWithItsOrder_andAFileCanBeTakenOut() {
        runBlocking { fixture.merge(series[0], series[1], trip) }
        player.show(series[0])
        player.await { player.lengthMs == 30_000L }
        openPicker()

        player.tap("${series[1].name} 빼기")
        player.press("2개 이어서 보기")

        player.await { player.lengthMs == 20_000L }
        assertEquals(listOf(contentOf(series[0], trip)), groups())
    }

    @Test
    fun takingEveryFileOut_dissolvesTheGroup() {
        runBlocking { fixture.merge(series[0], series[1]) }
        player.show(series[0])
        player.await { player.lengthMs == 20_000L }
        openPicker()

        player.tap("${series[1].name} 빼기")
        player.press("이어서 보기 풀기")

        player.await { player.lengthMs == 10_000L }
        assertEquals(emptyList<List<String>>(), groups())
    }

    @Test
    fun aFileThatCannotBeRead_isLeftOutWithAMessage() {
        fixture.identities.setFingerprint(series[2].path, null)
        player.show(series[0])
        openPicker()
        pick(series[1])
        pick(series[2])

        player.press("3개 이어서 보기")

        player.await { player.lengthMs == 20_000L }
        assertEquals("읽을 수 없는 파일 1개를 뺐습니다", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun onlyFilesThatCannotBeRead_makeNoGroupAndSaySo() {
        fixture.identities.setFingerprint(series[2].path, null)
        player.show(series[0])
        openPicker()
        pick(series[2])

        player.press("2개 이어서 보기")

        player.await { ShadowToast.getTextOfLatestToast() == "파일을 이어 붙이지 못했습니다" }
        assertEquals(emptyList<List<String>>(), groups())
    }
}
