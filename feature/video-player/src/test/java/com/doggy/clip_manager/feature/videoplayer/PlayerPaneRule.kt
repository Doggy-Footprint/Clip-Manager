package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import com.doggy.clip_manager.core.data.operation.NameChange
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.extension.ClipRange
import com.doggy.clip_manager.core.extension.FileInfoEditor
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import java.io.File

private const val TIMEOUT_MS = 5_000L

internal val seekBar = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)

internal data class EditStart(val path: String, val durationUs: Long, val range: ClipRange?)

internal class ShownPlayer(private val rule: AndroidComposeTestRule<*, ComponentActivity>, val fixture: PlayerFixture = PlayerFixture()) {
    val navigator = FakeNavigator()
    val edits = mutableListOf<EditStart>()
    var infoEditor: FileInfoEditor? = null
    var onRename: (suspend (File, String) -> NameChange)? = null
    var onSaveScene: ((FilePlace) -> Unit)? = null
    var onSaveSound: ((File, Int?) -> Unit)? = null
    private var viewModel by mutableStateOf(fixture.viewModel())
    private val metadataViewModel = fixture.metadataViewModel()

    fun show(video: File, vararg queue: File, plays: File = video) {
        navigator.open(OpenRequest.Video(video.path), queue.map { OpenRequest.Video(it.path) })
        rule.setContent {
            ClipTheme(dynamicColor = false) {
                val request = navigator.openState.videoSlot?.request
                PlayerPane(
                    path = request?.path,
                    isFullscreen = false,
                    onToggleFullscreen = {},
                    onClose = navigator::closeVideo,
                    host = PlayerHost(
                        queue = request?.let { remember(navigator.openState) { playQueue(navigator, it) } },
                        onStartEdit = { path, durationUs, range -> edits += EditStart(path, durationUs, range) },
                        onRename = onRename,
                        infoEditor = infoEditor,
                        onSaveScene = onSaveScene,
                        onSaveSound = onSaveSound,
                        coverViewModel = { remember { fixture.coverViewModel() } },
                        mergeViewModel = { remember { fixture.mergeViewModel() } },
                    ),
                    viewModel = viewModel,
                    metadataViewModel = metadataViewModel,
                )
            }
        }
        awaitPlaying(plays)
    }

    fun restartTheApp(video: File) {
        navigator.closeVideo()
        rule.waitForIdle()
        viewModel = fixture.viewModel()
        open(video)
    }

    fun open(video: File, vararg queue: File) {
        navigator.open(OpenRequest.Video(video.path), queue.map { OpenRequest.Video(it.path) })
        awaitPlaying(video)
    }

    fun awaitPlaying(video: File) = await { ShadowTrackPlayer.playing && ShadowTrackPlayer.playingFile == video.name && shownName == video.name }

    fun await(condition: () -> Boolean) = rule.waitRunningMain(TIMEOUT_MS, condition)

    fun playToTheEnd() {
        ShadowTrackPlayer.ended = true
    }

    fun seekTo(positionMs: Long) {
        rule.onNode(seekBar).performSemanticsAction(SemanticsActions.SetProgress) { it(positionMs.toFloat()) }
        rule.waitForIdle()
    }

    fun tap(description: String) {
        rule.onNode(desc(description)).performClick()
        rule.waitForIdle()
    }

    fun chooseInMenu(text: String) {
        tap(Desc.MORE)
        rule.onNodeWithText(text).performScrollTo().performClick()
        rule.waitForIdle()
    }

    fun press(text: String) {
        rule.onNodeWithText(text).performClick()
        rule.waitForIdle()
    }

    fun shows(text: String): Boolean = rule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    val shownName: String? get() = navigator.openState.video?.let { File(it).name }

    val positionMs: Long get() = seekBarInfo().current.toLong()

    val lengthMs: Long get() = seekBarInfo().range.endInclusive.toLong()

    private fun seekBarInfo() = rule.onNode(seekBar).fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
}
