package com.doggy.clip_manager.feature.audioplayer

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.data.settings.AppSettingsRepository
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject

internal class FloatingPlayer @Inject constructor(
    private val playback: AudioPlayback,
    private val switch: FloatingSwitch,
    private val appSettings: AppSettingsRepository,
) {
    private val needed: Flow<Boolean> = combine(switch.on, playback.appVisible, playback.state) { on, appVisible, now ->
        on && !appVisible && now != null && now.playback !is PlaybackState.Completed
    }.distinctUntilChanged()

    suspend fun follow(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val window = FloatingWindow(context) { Content(context) }
        try {
            needed.collect { if (it) window.show() else window.hide() }
        } finally {
            window.hide()
        }
    }

    @Composable
    private fun Content(context: Context) {
        val now by playback.state.collectAsStateWithLifecycle()
        val theme by appSettings.themeMode.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
        val scope = rememberCoroutineScope()
        ClipTheme(darkTheme = if (theme == ThemeMode.SYSTEM) isSystemInDarkTheme() else theme == ThemeMode.DARK) {
            now?.let {
                FloatingPlayerCard(
                    now = it,
                    controls = playback,
                    onOpenApp = { context.openApp() },
                    onTurnOff = { scope.launch { switch.turn(on = false) } },
                )
            }
        }
    }
}

private fun Context.openApp() {
    packageManager.getLaunchIntentForPackage(packageName)?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
internal fun FloatingPlayerCard(now: NowPlaying, controls: AudioControls, onOpenApp: () -> Unit, onTurnOff: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.width(280.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    now.subtitleLine ?: now.title,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            onClickLabel = stringResource(R.string.feature_audio_player_floating_open_app),
                            role = Role.Button,
                            onClick = onOpenApp,
                        )
                        .heightIn(min = 48.dp)
                        .wrapContentHeight()
                        .padding(start = 16.dp, top = 4.dp, bottom = 4.dp),
                )
                IconButton(onClick = onTurnOff) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.feature_audio_player_floating_turn_off))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                SkipButton(SkipTo.PREVIOUS, now.canPrevious, controls::previous)
                IconButton(onClick = controls::toggle, enabled = now.playback is PlaybackState.Loaded) { PlayPauseIcon(now.playback) }
                SkipButton(SkipTo.NEXT, now.canNext, controls::next)
            }
        }
    }
}
