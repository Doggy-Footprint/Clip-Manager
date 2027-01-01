package com.doggy.clip_manager.feature.audioplayer

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaMetadata
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.model.Bookmark
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi")
class AudioPlayerPaneScreenshotTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val lesson = NowPlaying(
        queue = listOf(audio("lesson.mp3")),
        current = audio("lesson.mp3"),
        fingerprint = "fp",
        playback = PlaybackState.Playing(185_000),
        canPrevious = false,
        canNext = true,
        repeat = RepeatMode.OFF,
        shuffle = false,
        speed = 1f,
        metadata = MediaMetadata.EMPTY,
        subtitleLine = "안녕하세요, 오늘은 두 줄이 넘어갈 만큼 긴 자막이 나옵니다",
        details = TrackDetails(),
    )
    private val tools = TrackTools(canKeepInfo = true, floating = false, canEditInfo = true)
    private val tagged = pausedPane.copy(
        tags = AudioTags(title = "Orange Tone", artist = "Clip Manager", album = "Fixtures"),
        canPrevious = true,
        canNext = true,
        repeat = RepeatMode.ALL,
        shuffle = true,
        speed = 1.5f,
        bookmarks = listOf(20_000L, 120_000L).mapIndexed { id, at -> Bookmark(id.toLong(), "fp", MediaKind.AUDIO, at) },
        tools = tools,
    )

    @Test
    fun tablet_pausedInAQueue_showsTagsRepeatShuffleAndSpeed() {
        capture("S1_tablet_taggedPausedInAQueue", tagged)
    }

    @Test
    fun tablet_unreadableFile_fallsBackToTheFileName() {
        capture("S2_tablet_unreadableFile", pausedPane.copy(playback = PlaybackState.Error, positionMs = 0, tools = TrackTools(floating = false)))
    }

    @Test
    fun tablet_shuffleAndRepeatOff_showPlainIcons() {
        capture("S4_tablet_shuffleAndRepeatOff", tagged.copy(repeat = RepeatMode.OFF, shuffle = false))
    }

    @Test
    fun tablet_dark_keepsBookmarksAndToolsReadable() {
        capture("tablet_dark", tagged.copy(tools = tools.copy(floating = true)), dark = true)
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-420dpi")
    fun phone_aRunningSleepTimer_showsTheTimeLeft() {
        capture("phone_sleepTimer", tagged.copy(tools = tools.copy(sleep = SleepTools(Sleep.In(1_785_000), trackLeftMs = null))))
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-420dpi")
    fun phoneLandscape_artworkShrinksToFit() {
        capture("S3_phoneLandscape_artworkShrinks", tagged.copy(playback = PlaybackState.Playing(185_000)))
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-420dpi")
    fun phone_chosenCover_fillsTheArtwork() {
        val cover = FileOperationSource.Local(fileOf("cover.png", picture(Color.rgb(230, 140, 40))))
        rule.setPane(tagged.copy(covers = listOf(cover, cover)))
        rule.waitRunningMain(5_000) { rule.onAllNodesWithContentDescription("앨범 아트 1/2").fetchSemanticsNodes().isNotEmpty() }
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNodeWithContentDescription("앨범 아트 1/2").assertExists()

        rule.onRoot().captureRoboImage(path("phone_chosenCover"))
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-420dpi")
    fun halfOfAPhone_putsTheTitleBesideTheArtwork() {
        captureCard("halfPhone") {
            Box(Modifier.width(287.dp).height(290.dp)) { AudioPlayerPane(tagged, RecordingControls(), loadPicture = ::localPicture) }
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-420dpi")
    fun miniBar_showsTheTitleAndButtons() {
        captureCard("miniBar") { MiniBars() }
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-420dpi")
    fun miniBar_dark() {
        captureCard("miniBar_dark", dark = true) { MiniBars() }
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-420dpi")
    fun floatingCard_showsTheSubtitleLine() {
        captureCard("floatingCard") { FloatingCard() }
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-420dpi")
    fun floatingCard_dark() {
        captureCard("floatingCard_dark", dark = true) { FloatingCard() }
    }

    @Test
    fun wideMiniBar_addsPreviousAndNext() {
        captureCard("wideMiniBar") { MiniBars("아주 긴 제목이 붙어서 한 줄에는 도저히 다 들어가지 않는 트랙", width = 440.dp, skips = true) }
    }

    @Composable
    private fun MiniBars(title: String = "Orange Tone, the long version", width: Dp = 272.dp, skips: Boolean = false) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.padding(16.dp).width(width).height(56.dp),
        ) {
            val titled = lesson.copy(metadata = MediaMetadata.Builder().setTitle(title).build())
            MiniPlayerBar(titled, RecordingControls(), skips, onReturn = {}, onClose = {})
        }
    }

    @Composable
    private fun FloatingCard() {
        Box(Modifier.padding(16.dp)) { FloatingPlayerCard(lesson, RecordingControls(), onOpenApp = {}, onTurnOff = {}) }
    }

    private fun capture(name: String, state: AudioPaneState, dark: Boolean = false) {
        rule.setPane(state, dark = dark)
        rule.onRoot().captureRoboImage(path(name))
    }

    private fun captureCard(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        rule.setContent {
            ClipTheme(darkTheme = dark, dynamicColor = false) {
                Surface(Modifier.testTag("card")) { content() }
            }
        }
        rule.onNodeWithTag("card").captureRoboImage(path(name))
    }

    private fun path(name: String) = "src/test/screenshots/AudioPlayerPane_$name.png"
}
