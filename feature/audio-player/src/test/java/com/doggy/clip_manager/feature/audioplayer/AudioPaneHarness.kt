package com.doggy.clip_manager.feature.audioplayer

import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenState
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File

internal class RecordingControls : AudioControls {
    var toggles = 0
    val seeks = mutableListOf<Long>()
    var previous = 0
    var next = 0

    override fun toggle() {
        toggles++
    }

    override fun seekTo(positionMs: Long) {
        seeks += positionMs
    }

    override fun previous() {
        previous++
    }

    override fun next() {
        next++
    }
}

internal val pausedPane = AudioPaneState(
    fileName = "02_second_tone.mp3",
    tags = AudioTags(),
    playback = PlaybackState.Paused(185_000),
    positionMs = 65_000,
    canPrevious = false,
    canNext = false,
)

internal fun AndroidComposeTestRule<*, ComponentActivity>.setPane(state: AudioPaneState, controls: AudioControls = RecordingControls()) {
    setContent {
        ClipTheme(dynamicColor = false) {
            Surface { AudioPlayerPane(state, controls) }
        }
    }
}

internal fun audio(name: String) = OpenRequest.File(FileOperationSource.Local(File("/sdcard/test/audio/$name")))

internal val OpenRequest.File.path: String get() = (source as FileOperationSource.Local).file.path

internal class FakeNavigator(current: OpenRequest, queue: List<OpenRequest> = emptyList()) : ExtensionNavigator {
    override var openState: OpenState by mutableStateOf(OpenState().open(current, queue))
        private set
    override val isFullscreen: Boolean = false

    override fun open(request: OpenRequest, queue: List<OpenRequest>) {
        openState = openState.open(request, queue)
    }

    override fun adjacent(from: OpenRequest, offset: Int): OpenRequest? = openState.adjacent(from, offset)

    override fun openAdjacent(from: OpenRequest, offset: Int) {
        openState = openState.openAdjacent(from, offset)
    }

    override fun closeOverlay() {
        openState = openState.closeOverlay()
    }

    override fun setFullscreen(fullscreen: Boolean) = Unit

    override fun openSettings(sectionId: String?) = Unit
}

internal class FakeAudioPlayer : AudioPlayer {
    override var state: PlaybackState by mutableStateOf(PlaybackState.Idle)
        private set
    override val positionMs: Long = 0L
    val loads = mutableListOf<String>()
    private var onCompleted: () -> Unit = {}

    override fun load(path: String, onCompleted: () -> Unit) {
        loads += path
        this.onCompleted = onCompleted
        state = PlaybackState.Playing(185_000)
    }

    override fun toggle() = Unit

    override fun seekTo(positionMs: Long) = Unit

    fun complete() {
        state = PlaybackState.Completed(185_000)
        onCompleted()
    }
}

internal fun AndroidComposeTestRule<*, ComponentActivity>.setScreen(navigator: FakeNavigator, player: AudioPlayer) {
    setContent {
        ClipTheme(dynamicColor = false) {
            CompositionLocalProvider(LocalExtensionNavigator provides navigator) {
                val request = navigator.openState.current as OpenRequest.File
                Surface { AudioPlayerScreen(request, request.path, player, readTags = { AudioTags() }) }
            }
        }
    }
}
