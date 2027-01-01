package com.doggy.clip_manager.feature.audioplayer

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.FileInfoEditor
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenState
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.withContext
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

@OptIn(ExperimentalTestApi::class)
internal fun mainThreadComposeRule() = createAndroidComposeRule<ComponentActivity>(effectContext = StandardTestDispatcher())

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

internal fun AndroidComposeTestRule<*, ComponentActivity>.setPane(
    state: AudioPaneState,
    controls: AudioControls = RecordingControls(),
    dark: Boolean = false,
) {
    setContent {
        ClipTheme(darkTheme = dark, dynamicColor = false) {
            Surface { AudioPlayerPane(state, controls, loadPicture = ::localPicture, modifier = Modifier.fillMaxSize()) }
        }
    }
}

internal suspend fun localPicture(source: FileOperationSource): Bitmap? =
    withContext(Dispatchers.IO) { decodeImage((source as FileOperationSource.Local).file.readBytes()) }

internal fun audio(name: String) = OpenRequest.File(FileOperationSource.Local(File("/sdcard/test/audio/$name")))

internal fun workOf(zip: File) = OpenRequest.File(FileOperationSource.Local(zip), ViewerKind.AUDIO)

internal class FakeNavigator(current: OpenRequest, queue: List<OpenRequest> = emptyList()) : ExtensionNavigator {
    override var openState: OpenState by mutableStateOf(OpenState().open(current, queue))
        private set
    private var covering by mutableStateOf(false)
    override val isFullscreen: Boolean get() = covering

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

    override fun setFullscreen(fullscreen: Boolean) {
        covering = fullscreen
    }

    override fun openSettings(sectionId: String?) = Unit

    override val browsing: FileOperationSource? = null

    override fun browse(archive: FileOperationSource) = Unit

    override fun consumeBrowse() = Unit
}

internal val FakeNavigator.current: OpenRequest get() = checkNotNull(openState.current)

internal val appContext: Context get() = ApplicationProvider.getApplicationContext()

internal fun testPlayer(seed: Int = 7, extract: Extract = { error("not archived: $it") }): ExoPlayer =
    queuePlayer(appContext, extract, Random(seed))

internal fun loadedPlayer(request: OpenRequest.File, durationMs: Long = 185_000) = FakePlayer(durationMs).apply {
    setMediaItem(request.mediaItem())
    prepare()
}

internal fun awaitUntil(describe: () -> String = { "condition not met" }, condition: () -> Boolean) {
    repeat(500) {
        if (condition()) return
        ShadowLooper.idleMainLooper(10, TimeUnit.MILLISECONDS)
        Thread.sleep(2)
    }
    check(condition(), describe)
}

internal fun AndroidComposeTestRule<*, ComponentActivity>.setScreen(
    navigator: FakeNavigator,
    player: Player,
    bed: AudioTestBed = AudioTestBed(),
    infoEditor: FileInfoEditor? = null,
): AudioPlayback = bed.playback(player).also { playback ->
    setContent {
        ClipTheme(dynamicColor = false) {
            CompositionLocalProvider(LocalExtensionNavigator provides navigator) {
                Surface {
                    AudioPlayerScreen(navigator.openState.current as OpenRequest.File, playback, bed.covers, bed.floating, infoEditor, navigator::closeOverlay)
                }
            }
        }
    }
}
