package com.doggy.clip_manager.feature.videoplayer

import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

@Composable
internal fun PlayerSurface(screens: List<VideoScreen>, modifier: Modifier) {
    val (upright, turned) = screens.partition { it.clockwiseDegrees == 0 }
    Box(modifier, propagateMinConstraints = true) {
        upright.forEach { key(it) { UprightPlayerSurface(it) } }
        turned.forEach { key(it) { TurnedPlayerSurface(it) } }
    }
}

@Composable
private fun UprightPlayerSurface(screen: VideoScreen) {
    AndroidView(
        factory = { context ->
            SurfaceView(context).apply {
                holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) = screen.appear(holder.surface)

                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}

                    override fun surfaceDestroyed(holder: SurfaceHolder) = screen.disappear()
                })
            }
        },
    )
}
