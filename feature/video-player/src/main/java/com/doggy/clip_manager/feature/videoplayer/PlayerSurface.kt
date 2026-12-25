package com.doggy.clip_manager.feature.videoplayer

import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.doggy.clip_manager.feature.videoplayer.engine.NativePlayer

@Composable
internal fun PlayerSurface(player: NativePlayer, modifier: Modifier) = key(player) {
    val viewRotation = remember { player.viewRotationDegrees() }
    if (viewRotation != 0) {
        TurnedPlayerSurface(player, viewRotation, modifier)
    } else {
        UprightPlayerSurface(player, modifier)
    }
}

@Composable
private fun UprightPlayerSurface(player: NativePlayer, modifier: Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            SurfaceView(context).apply {
                holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) {
                        player.setSurface(holder.surface)
                    }

                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}

                    override fun surfaceDestroyed(holder: SurfaceHolder) {
                        player.setSurface(null)
                    }
                })
            }
        },
    )
}
