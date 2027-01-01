package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextReplacement
import com.doggy.clip_manager.core.data.operation.NameChange
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.MediaKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi", shadows = [ShadowTrackPlayer::class])
class PlayerRenameTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val player by lazy {
        ShownPlayer(rule).apply {
            onRename = { file, name ->
                val renamed = File(file.parentFile, name)
                if (renamed.exists()) {
                    NameChange.AlreadyExists
                } else {
                    check(file.renameTo(renamed))
                    fixture.identities.onMoved(file.path, renamed.path)
                    NameChange.Done(renamed)
                }
            }
        }
    }
    private lateinit var before: File
    private lateinit var clip: File
    private lateinit var after: File

    @Before
    fun prepareQueue() {
        ShadowTrackPlayer.reset()
        ShadowTrackPlayer.durationMs = 60_000
        before = temp.newFile("a.mp4")
        clip = temp.newFile("clip.mp4")
        after = temp.newFile("z.mp4")
    }

    private fun showClip() {
        player.fixture.identify(clip)
        runBlocking { player.fixture.metadata.addBookmark(player.fixture.fingerprintOf(clip), MediaKind.VIDEO, 42_000) }
        player.show(clip, before, clip, after)
        ShadowTrackPlayer.positionMs = 17_000
    }

    private fun rename(to: String) {
        player.chooseInMenu("이름 바꾸기")
        rule.onNodeWithTag("nameField").performTextReplacement(to)
        player.press("확인")
    }

    private fun bookmarkMarkers() = rule.onAllNodesWithTag(Desc.MARKER_TAG, useUnmergedTree = true).fetchSemanticsNodes().size

    @Test
    fun renamingThePlayingVideo_keepsItsPositionQueueAndInformation() {
        showClip()
        rule.waitForIdle()
        assertEquals(1, bookmarkMarkers())

        rename("holiday.mp4")

        player.await { player.shows("holiday.mp4") }
        val renamed = File(clip.parentFile, "holiday.mp4")
        assertTrue(renamed.isFile)
        assertEquals("the video was opened again", clip.name, ShadowTrackPlayer.playingFile)
        assertTrue(ShadowTrackPlayer.playing)
        assertTrue(ShadowTrackPlayer.seeks.isEmpty())
        assertEquals(17_000L, player.positionMs)
        assertEquals(1, bookmarkMarkers())
        assertEquals(listOf(before, renamed, after).map { OpenRequest.Video(it.path) }, player.navigator.openState.videoSlot?.queue)
        assertEquals(renamed.path, player.navigator.openState.video)

        player.tap(Desc.NEXT)
        player.awaitPlaying(after)
    }

    @Test
    fun renamingWhileShuffling_goesOnInTheSameRound() {
        runBlocking { player.fixture.settings.update { copy(shuffle = true) } }
        showClip()
        player.tap(Desc.NEXT)
        player.await { ShadowTrackPlayer.playing && ShadowTrackPlayer.playingFile in listOf(before.name, after.name) }
        val last = if (ShadowTrackPlayer.playingFile == before.name) after else before

        rename("holiday.mp4")

        player.await { player.shows("holiday.mp4") }
        player.tap(Desc.PREVIOUS)
        player.awaitPlaying(clip)
        player.playToTheEnd()
        player.awaitPlaying(File(clip.parentFile, "holiday.mp4"))
        player.playToTheEnd()
        player.awaitPlaying(last)
    }

    @Test
    fun aRenamedPartOfAGroup_staysInTheGroup_andKeepsTheRepeatedRange() {
        runBlocking { player.fixture.merge(clip, after) }
        player.show(clip)
        player.await { player.lengthMs == 120_000L }
        player.chooseInMenu("구간 반복")
        player.press("A 시작점")

        rename("holiday.mp4")

        player.await { player.shows("holiday.mp4") && player.lengthMs == 120_000L }
        assertTrue(player.shows("1/2"))
        assertTrue(player.shows("A 0:01"))
        player.playToTheEnd()
        player.awaitPlaying(after)
    }

    @Test
    fun aNameThatIsTaken_isRefusedInTheDialog() {
        showClip()

        rename("z.mp4")

        rule.onNodeWithTag("nameField").assertExists()
        assertEquals(clip.path, player.navigator.openState.video)
        assertTrue(clip.isFile)
    }
}
