package com.doggy.clip_manager.feature.videoplayer

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.ui.viewinterop.AndroidView

internal fun turnedVideoMatrix(clockwiseDegrees: Int, width: Int, height: Int): Matrix = Matrix().apply {
    if (width <= 0 || height <= 0) return@apply
    val centerX = width / 2f
    val centerY = height / 2f
    if (clockwiseDegrees % 180 != 0) setScale(height.toFloat() / width, width.toFloat() / height, centerX, centerY)
    postRotate(clockwiseDegrees.toFloat(), centerX, centerY)
}

@Composable
internal fun TurnedPlayerSurface(screen: VideoScreen) {
    AndroidView(
        factory = { context ->
            TextureView(context).apply {
                addOnLayoutChangeListener { view, left, top, right, bottom, _, _, _, _ ->
                    (view as TextureView).setTransform(turnedVideoMatrix(screen.clockwiseDegrees, right - left, bottom - top))
                }
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    private var surface: Surface? = null

                    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                        surface = Surface(texture).also(screen::appear)
                    }

                    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {}

                    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                        screen.disappear()
                        surface?.release()
                        surface = null
                        return true
                    }

                    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {}
                }
            }
        },
    )
}
