package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.doggy.clip_manager.feature.videoplayer.engine.NativePlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val PICTURE_POLL_MS = 10L
private const val LONGEST_PICTURE_WAIT_MS = 2_000L

internal class VideoDisplay(private val scope: CoroutineScope) {
    var screens: List<VideoScreen> by mutableStateOf(emptyList())
        private set
    var aspectRatio: Float? by mutableStateOf(null)
        private set
    private var arriving: Job? = null

    fun show(player: NativePlayer) {
        arriving?.cancel()
        val holdsAPicture = screens.isNotEmpty()
        val degrees = player.viewRotationDegrees()
        val screen = screens.firstOrNull { it.clockwiseDegrees == degrees } ?: VideoScreen(degrees).also { screens = screens + it }
        screen.handTo(player)
        if (!holdsAPicture) return settle(screen, player)
        arriving = scope.launch {
            withTimeoutOrNull(LONGEST_PICTURE_WAIT_MS) { while (player.isSeeking()) delay(PICTURE_POLL_MS) }
            settle(screen, player)
        }
    }

    fun clear() {
        arriving?.cancel()
        screens = emptyList()
    }

    private fun settle(screen: VideoScreen, player: NativePlayer) {
        screens = listOf(screen)
        val width = player.videoWidth()
        val height = player.videoHeight()
        aspectRatio = if (width > 0 && height > 0) width.toFloat() / height else null
    }
}
