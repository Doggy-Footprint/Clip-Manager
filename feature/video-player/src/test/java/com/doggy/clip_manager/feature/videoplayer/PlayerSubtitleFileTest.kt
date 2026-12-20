package com.doggy.clip_manager.feature.videoplayer

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.ActivityOptionsCompat
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaMetadataRepository
import com.doggy.clip_manager.core.testing.repository.TestRecentPlaybackRepository
import java.io.File
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi", shadows = [ShadowTrackPlayer::class])
class PlayerSubtitleFileTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val viewModel = PlayerViewModel(TestRecentPlaybackRepository(), PlaybackSpeedSession())
    private val metadataViewModel = MediaMetadataViewModel(TestMediaIdentityRepository(), TestMediaMetadataRepository())
    private val deviceLocale = Locale.getDefault()
    private lateinit var documents: TestSubtitleDocuments
    private var picked: Uri? = null
    private val launched = mutableListOf<Any?>()

    private val pickerOwner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                launched += input
                dispatchResult(requestCode, picked)
            }
        }
    }

    @Before
    fun onAKoreanDeviceWithADocumentProvider() {
        ShadowTrackPlayer.reset()
        ShadowTrackPlayer.positionMs = 2_000
        Locale.setDefault(Locale.KOREA)
        documents = Robolectric.setupContentProvider(TestSubtitleDocuments::class.java, TestSubtitleDocuments.AUTHORITY)
    }

    @After
    fun restoreLocale() = Locale.setDefault(deviceLocale)

    private fun document(id: String, displayName: String, bytes: ByteArray): Uri =
        documents.serve(id, displayName, temp.newFile("document-$id").apply { writeBytes(bytes) })

    private fun srt(text: String) = "1\n00:00:01,000 --> 00:00:04,000\n$text\n".toByteArray()

    private fun show(video: File) {
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides pickerOwner) {
                ClipTheme(dynamicColor = false) {
                    PlayerPane(
                        path = video.path,
                        isFullscreen = false,
                        onToggleFullscreen = {},
                        viewModel = viewModel,
                        metadataViewModel = metadataViewModel,
                    )
                }
            }
        }
        rule.waitRunningMain(5_000) { viewModel.isPlaying }
        rule.runOnIdle { viewModel.pause() }
    }

    private fun awaitText(text: String) {
        rule.waitRunningMain(5_000) { rule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun choice(label: String) = hasText(label) and isSelectable()

    private fun openMenu() {
        rule.onNode(desc(Desc.MORE)).performClick()
        rule.waitForIdle()
    }

    private fun pick(document: Uri) {
        picked = document
        rule.onNode(desc(OPEN_FILE)).performScrollTo().performClick()
        rule.waitForIdle()
    }

    private fun assertToast(message: String) {
        rule.waitRunningMain(5_000) { ShadowToast.getTextOfLatestToast() != null }
        assertEquals(message, ShadowToast.getTextOfLatestToast())
        rule.onNode(choice("트랙 1")).performScrollTo().assertIsSelected()
    }

    @Test
    fun pickingASamiFile_listsItsClassesByDisplayName_selectsTheDeviceLanguage_andShowsItWhilePaused() {
        show(temp.newFile("movie.mkv"))
        openMenu()

        pick(document("7", "subs.smi", koreanAndEnglishSami))

        awaitText("안녕하세요")
        rule.onNode(choice("subs.smi · 한국어")).performScrollTo().assertIsSelected()
        rule.onNode(choice("subs.smi · 영어")).performScrollTo().assertExists()
        assertEquals(listOf(listOf("*/*")), launched.map { (it as Array<*>).toList() })
    }

    @Test
    fun aPickedFileNamedLikeTheSidecar_isListedNextToIt_andEachShowsItsOwnText() {
        val video = temp.newFile("movie.mkv")
        File(temp.root, "movie.srt").writeBytes(srt("from the sidecar"))
        show(video)
        awaitText("from the sidecar")
        openMenu()

        pick(document("8", "movie.srt", srt("from the picker")))

        awaitText("from the picker")
        val sameName = rule.onAllNodes(choice("movie.srt"))
        sameName.assertCountEquals(2)
        sameName[1].assertIsSelected()
        sameName[0].performScrollTo().performClick()
        awaitText("from the sidecar")
        rule.onNodeWithText("from the picker", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun pickingTheSameDocumentTwice_listsItOnce() {
        show(temp.newFile("movie.mkv"))
        openMenu()
        val sami = document("7", "subs.smi", koreanAndEnglishSami)

        pick(sami)
        awaitText("안녕하세요")
        rule.onNode(choice("subs.smi · 영어")).performScrollTo().performClick()
        awaitText("Hello there")
        pick(sami)

        awaitText("안녕하세요")
        rule.onAllNodes(choice("subs.smi · 한국어")).assertCountEquals(1)
        rule.onAllNodes(choice("subs.smi · 영어")).assertCountEquals(1)
    }

    @Test
    fun pickingAFile_keepsTheSyncOffset() {
        show(temp.newFile("movie.mkv"))
        openMenu()
        repeat(2) { rule.onNode(desc(LATER)).performScrollTo().performClick() }

        pick(document("8", "picked.srt", srt("from the picker")))

        awaitText("from the picker")
        rule.onNodeWithText("0.2초 늦게").assertExists()
    }

    @Test
    fun openingAnotherVideo_dropsThePickedFile() {
        show(temp.newFile("movie.mkv"))
        openMenu()
        pick(document("8", "picked.srt", srt("from the picker")))
        awaitText("from the picker")

        rule.runOnIdle { viewModel.open(temp.newFile("other.mkv").path) }

        assertEquals(emptyList<ExternalSubtitles>(), viewModel.trackChoices.externalSubtitles)
    }

    @Test
    fun aFileThatIsNotASubtitle_saysTheFormatIsUnsupported() {
        show(temp.newFile("movie.mkv"))
        openMenu()

        pick(document("9", "notes.txt", srt("not a subtitle format")))

        assertToast("지원하지 않는 자막 형식입니다")
    }

    @Test
    fun aFileOverTheSizeLimit_saysItIsTooLarge() {
        show(temp.newFile("movie.mkv"))
        openMenu()

        pick(document("9", "huge.srt", srt("too much") + ByteArray(8 * 1024 * 1024) { ' '.code.toByte() }))

        assertToast("자막 파일이 너무 큽니다")
    }

    @Test
    fun aSubtitleFileWithoutCues_saysItHasNoSubtitles() {
        show(temp.newFile("movie.mkv"))
        openMenu()

        pick(document("9", "empty.srt", "not a subtitle".toByteArray()))

        assertToast("파일에 자막이 없습니다")
    }

    @Test
    fun aDocumentThatCannotBeOpened_saysItCannotBeRead() {
        show(temp.newFile("movie.mkv"))
        openMenu()

        pick(documents.serve("9", "gone.srt", File(temp.root, "missing.srt")))

        assertToast("자막 파일을 읽을 수 없습니다")
    }

    private companion object {
        const val OPEN_FILE = "자막 파일 열기"
        const val LATER = "자막을 0.1초 늦게 표시"
    }
}
