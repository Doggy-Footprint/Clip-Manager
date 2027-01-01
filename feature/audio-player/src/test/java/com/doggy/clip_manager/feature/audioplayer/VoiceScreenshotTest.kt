package com.doggy.clip_manager.feature.audioplayer

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isPopup
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestAppSettingsRepository
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h740dp-420dpi")
class VoiceScreenshotTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val artwork = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(230, 140, 40)) }.asImageBitmap()
    private val speaking = pausedPane.copy(
        fileName = "01_track.mp3",
        tags = AudioTags(artwork = artwork),
        playback = PlaybackState.Playing(185_000),
        canNext = true,
        lines = listOf(
            "어서 와, 기다리고 있었어.",
            "오늘은 비가 와서 조금 늦었지?",
            "괜찮아, 여기 앉아서 따뜻한 차부터 한 잔 마시고 천천히 이야기하자. 급한 일은 없으니까.",
            "응, 그렇게 말해 줘서 고마워.",
            "그럼 시작할게.",
        ).mapIndexed { index, text -> SubtitleLine(index * 30_000L, text) },
        lineIndex = 2,
        tools = TrackTools(
            canKeepInfo = true,
            floating = false,
            subtitles = listOf(Subtitle("01_track.ko.srt", "ko"), Subtitle("sub/01_track.ja.lrc", "ja"), Subtitle("01_track.vtt", null)),
            subtitle = Subtitle("01_track.ko.srt", "ko"),
        ),
    )

    private fun show(dark: Boolean = false, content: @Composable () -> Unit) {
        rule.setContent { ClipTheme(darkTheme = dark, dynamicColor = false) { Surface(Modifier.testTag("shot")) { content() } } }
        rule.waitForIdle()
    }

    private fun showPlayer(dark: Boolean = false) = show(dark) {
        AudioPlayerPane(speaking, RecordingControls(), loadPicture = ::localPicture, modifier = Modifier.fillMaxSize())
    }

    private fun showWork(dark: Boolean = false) {
        val bed = AudioTestBed()
        val sound = { name: String -> name to name.toByteArray() }
        val zip = zipOf(
            "work_one.zip",
            sound("01_track.mp3"),
            "01_track.ko.srt" to ByteArray(0),
            "01_track.ja.lrc" to ByteArray(0),
            sound("disc2/02_track.mp3"),
            "disc2/02_track.vtt" to ByteArray(0),
            sound("disc2/03_아주 긴 제목이 붙어서 한 줄에는 도저히 다 들어가지 않는 보너스 트랙.mp3"),
            "art/pic_1.png" to picture(Color.rgb(230, 140, 40)),
        )
        val work = runBlocking {
            val favorite = checkNotNull(bed.library.identify(FileOperationSource.Archived(zip, "01_track.mp3"))?.fingerprint)
            bed.library.setFavorite(favorite, favorite = true)
            bed.voices.work(FileOperationSource.Local(zip))
        }
        val playing = OpenRequest.File(FileOperationSource.Archived(zip, "disc2/02_track.mp3")).mediaId
        show(dark) { Box(Modifier.fillMaxSize()) { VoiceWorkList(work, playing, bed.library, bed.covers::bitmap, onPlay = {}) } }
        rule.waitRunningMain(5_000) {
            rule.onAllNodes(hasContentDescription("즐겨찾기", substring = true) and isEnabled()).fetchSemanticsNodes().size == 3 &&
                rule.onAllNodes(hasContentDescription("앨범 아트")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.mainClock.advanceTimeBy(1_000)
    }

    private fun showSettings(dark: Boolean = false) {
        val settings = TestAppSettingsRepository()
        settings.voiceFolders.value = listOf("/storage/emulated/0/Music/ASMR", "/storage/emulated/0/Download/아주 긴 이름을 가진 폴더 안의 또 다른 폴더/보이스")
        val viewModel = voiceFolders(settings)
        show(dark) {
            Column(Modifier.width(288.dp).padding(16.dp)) {
                Text("음성 폴더", style = MaterialTheme.typography.titleLarge)
                VoiceFolders(viewModel)
            }
        }
    }

    private fun capture(name: String) = rule.onNodeWithTag("shot").captureRoboImage(path(name))

    private fun path(name: String) = "src/test/screenshots/Voice_$name.png"

    @Test
    fun player_showsThreeLinesUnderTheCover() {
        showPlayer()

        capture("player_phone")
    }

    @Test
    fun player_dark() {
        showPlayer(dark = true)

        capture("player_phone_dark")
    }

    @Test
    fun player_inHalfAPhone_keepsLinesAndControls() {
        show { Box(Modifier.width(287.dp).height(290.dp)) { AudioPlayerPane(speaking, RecordingControls(), loadPicture = ::localPicture) } }

        capture("player_halfPhone")
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-420dpi")
    fun player_onAPhoneInLandscape() {
        showPlayer()

        capture("player_phoneLandscape")
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-160dpi")
    fun player_onATablet() {
        showPlayer()

        capture("player_tablet")
    }

    @Test
    fun subtitleMenu_namesLanguagesAndFiles() {
        showPlayer()

        rule.onNodeWithContentDescription("자막 고르기").performClick()
        rule.waitForIdle()

        rule.onNodeWithText("01_track.vtt").assertExists()
        rule.onNode(isPopup()).captureRoboImage(path("subtitleMenu"))
    }

    @Test
    fun trackList_marksThePlayingTrack() {
        showWork()

        capture("trackList_phone")
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-160dpi")
    fun trackList_onATabletInTheDark() {
        showWork(dark = true)

        capture("trackList_tablet_dark")
    }

    @Test
    fun settings_listTheFolders() {
        showSettings()

        capture("settings_phone")
    }

    @Test
    fun settings_dark() {
        showSettings(dark = true)

        capture("settings_phone_dark")
    }

    @Test
    fun folderPicker_showsTheFoldersInside() {
        showSettings()
        rule.onNodeWithText("폴더 추가").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Music").performClick()
        rule.waitForIdle()

        rule.onNode(isDialog()).captureRoboImage(path("folderPicker"))
    }
}
