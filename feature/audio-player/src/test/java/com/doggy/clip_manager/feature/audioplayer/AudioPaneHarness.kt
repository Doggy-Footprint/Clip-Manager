package com.doggy.clip_manager.feature.audioplayer

import android.content.Context
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenState
import com.doggy.clip_manager.core.model.FileOperationSource
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.random.Random

internal class RecordingControls : AudioControls {
    var toggles = 0
    val seeks = mutableListOf<Long>()
    var previous = 0
    var next = 0
    var repeatCycles = 0
    var shuffleToggles = 0
    val speeds = mutableListOf<Float>()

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

    override fun cycleRepeat() {
        repeatCycles++
    }

    override fun toggleShuffle() {
        shuffleToggles++
    }

    override fun setSpeed(speed: Float) {
        speeds += speed
    }
}

internal val pausedPane = AudioPaneState(
    fileName = "02_second_tone.mp3",
    tags = AudioTags(),
    playback = PlaybackState.Paused(185_000),
    positionMs = 65_000,
    canPrevious = false,
    canNext = false,
    repeat = RepeatMode.OFF,
    shuffle = false,
    speed = 1f,
)

internal fun AndroidComposeTestRule<*, ComponentActivity>.setPane(state: AudioPaneState, controls: AudioControls = RecordingControls()) {
    setContent {
        ClipTheme(dynamicColor = false) {
            Surface { AudioPlayerPane(state, controls, Modifier.fillMaxSize()) }
        }
    }
}

internal fun audio(name: String) = OpenRequest.File(FileOperationSource.Local(File("/sdcard/test/audio/$name")))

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

    override fun closeVideo() {
        openState = openState.closeVideo()
    }

    override fun setFullscreen(fullscreen: Boolean) = Unit

    override fun openSettings(sectionId: String?) = Unit

    override val browsing: FileOperationSource? = null

    override fun browse(archive: FileOperationSource) = Unit

    override fun consumeBrowse() = Unit
}

internal val FakeNavigator.current: OpenRequest get() = checkNotNull(openState.current)

internal class FakePlayer(request: OpenRequest.File, durationMs: Long = 185_000) : SimpleBasePlayer(Looper.getMainLooper()) {
    private var state = State.Builder()
        .setAvailableCommands(Player.Commands.Builder().addAllCommands().build())
        .setPlaylist(listOf(MediaItemData.Builder(request.mediaId).setMediaItem(request.mediaItem()).setDurationUs(durationMs * 1000).build()))
        .setPlaybackState(Player.STATE_READY)
        .build()

    fun update(change: State.Builder.() -> Unit) {
        state = state.buildUpon().apply(change).build()
        invalidateState()
    }

    override fun getState(): State = state

    override fun handleSetPlayWhenReady(playWhenReady: Boolean) = done {
        setPlayWhenReady(playWhenReady, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int) = done {
        setCurrentMediaItemIndex(mediaItemIndex)
        setContentPositionMs(positionMs.coerceAtLeast(0))
        setPlaybackState(Player.STATE_READY)
    }

    private fun done(change: State.Builder.() -> Unit): ListenableFuture<*> {
        state = state.buildUpon().apply(change).build()
        return Futures.immediateVoidFuture()
    }
}

internal val appContext: Context get() = ApplicationProvider.getApplicationContext()

internal fun testPlayer(seed: Int = 7, extract: Extract = { error("not archived: $it") }): ExoPlayer =
    queuePlayer(appContext, extract, Random(seed))

internal fun awaitUntil(describe: () -> String = { "condition not met" }, condition: () -> Boolean) {
    repeat(500) {
        if (condition()) return
        ShadowLooper.idleMainLooper(10, TimeUnit.MILLISECONDS)
        Thread.sleep(2)
    }
    check(condition(), describe)
}

internal fun AndroidComposeTestRule<*, ComponentActivity>.setScreen(navigator: FakeNavigator, player: Player) {
    setContent {
        ClipTheme(dynamicColor = false) {
            CompositionLocalProvider(LocalExtensionNavigator provides navigator) {
                Surface { AudioPlayerScreen(navigator.openState.current as OpenRequest.File, player) }
            }
        }
    }
}
