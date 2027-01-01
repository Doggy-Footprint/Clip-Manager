package com.doggy.clip_manager.feature.audioplayer

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.RootContent
import com.doggy.clip_manager.core.model.ViewerKind
import javax.inject.Inject
import kotlin.math.roundToInt

private val BAR_MAX_WIDTH = 440.dp
private val BAR_WIDTH_WITH_SKIPS = 360.dp
private val BAR_HEIGHT = 56.dp
private val RAIL_CLEARANCE = 80.dp
private val EDGE = 8.dp
private val SNACKBAR_CLEARANCE = 72.dp

internal class MiniPlayer @Inject constructor(private val playback: AudioPlayback) : RootContent {
    @Composable
    override fun Content() {
        val navigator = LocalExtensionNavigator.current
        TellWhetherTheAppIsVisible(playback)
        PauseWhenAVideoOpens(playback, navigator)
        val now by playback.state.collectAsStateWithLifecycle()
        val screenOpen by playback.screenOpen.collectAsStateWithLifecycle()
        val minimized = now?.takeUnless { screenOpen || navigator.isFullscreen } ?: return
        MovableBar { width ->
            MiniPlayerBar(
                now = minimized,
                controls = playback,
                skips = width >= BAR_WIDTH_WITH_SKIPS,
                onReturn = { navigator.open(minimized.current, minimized.queue) },
                onClose = playback::close,
            )
        }
    }
}

@Composable
private fun TellWhetherTheAppIsVisible(playback: AudioPlayback) {
    val activity = LocalActivity.current
    LifecycleStartEffect(playback) {
        playback.appVisible.value = true
        onStopOrDispose { if (activity?.isChangingConfigurations != true) playback.appVisible.value = false }
    }
}

@Composable
private fun PauseWhenAVideoOpens(playback: AudioPlayback, navigator: ExtensionNavigator) {
    val video = navigator.openState.current?.takeIf { it.kind == ViewerKind.VIDEO }
    LaunchedEffect(playback, video) { if (video != null) playback.pause() }
}

@Composable
private fun MovableBar(bar: @Composable (width: Dp) -> Unit) {
    var movedX by rememberSaveable { mutableFloatStateOf(0f) }
    var movedY by rememberSaveable { mutableFloatStateOf(0f) }
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(EDGE)) {
        val width = minOf(BAR_MAX_WIDTH, maxWidth - RAIL_CLEARANCE)
        val (roomLeft, roomUp, roomDown) = with(LocalDensity.current) {
            Triple(
                (maxWidth - width).toPx(),
                (maxHeight - BAR_HEIGHT - SNACKBAR_CLEARANCE).toPx().coerceAtLeast(0f),
                SNACKBAR_CLEARANCE.toPx(),
            )
        }
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceVariant,
            shadowElevation = 6.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = SNACKBAR_CLEARANCE)
                .offset { IntOffset(movedX.coerceIn(-roomLeft, 0f).roundToInt(), movedY.coerceIn(-roomUp, roomDown).roundToInt()) }
                .width(width)
                .height(BAR_HEIGHT)
                .pointerInput(roomLeft, roomUp, roomDown) {
                    detectDragGestures { change, amount ->
                        change.consume()
                        movedX = (movedX.coerceIn(-roomLeft, 0f) + amount.x).coerceIn(-roomLeft, 0f)
                        movedY = (movedY.coerceIn(-roomUp, roomDown) + amount.y).coerceIn(-roomUp, roomDown)
                    }
                },
        ) { bar(width) }
    }
}

@Composable
internal fun MiniPlayerBar(now: NowPlaying, controls: AudioControls, skips: Boolean, onReturn: () -> Unit, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clickable(onClickLabel = stringResource(R.string.feature_audio_player_return), role = Role.Button, onClick = onReturn)
                .padding(horizontal = 16.dp),
        ) {
            Icon(ClipIcons.Audio, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                now.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        if (skips) SkipButton(SkipTo.PREVIOUS, now.canPrevious, controls::previous)
        IconButton(onClick = controls::toggle, enabled = now.playback is PlaybackState.Loaded) { PlayPauseIcon(now.playback) }
        if (skips) SkipButton(SkipTo.NEXT, now.canNext, controls::next)
        IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.feature_audio_player_close)) }
    }
}
