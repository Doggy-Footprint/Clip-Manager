package com.doggy.clip_manager.feature.imageviewer

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator

internal const val SLIDE_MILLIS = 5_000L

@Composable
internal fun SlideshowCover(onStop: () -> Unit) {
    val navigator = LocalExtensionNavigator.current
    DisposableEffect(navigator) {
        navigator.setFullscreen(true)
        onDispose { navigator.setFullscreen(false) }
    }
    HideSystemBars()
    val stop = stringResource(R.string.feature_image_viewer_slideshow_stop)
    Box(
        Modifier
            .fillMaxSize()
            .keepScreenOn()
            .semantics {
                contentDescription = stop
                role = Role.Button
                onClick {
                    onStop()
                    true
                }
            }
            .pointerInput(onStop) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    onStop()
                }
            },
    )
}

@Composable
private fun HideSystemBars() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = view.context.activity()?.window ?: return@DisposableEffect onDispose {}
        val bars = WindowCompat.getInsetsController(window, view)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { bars.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}
