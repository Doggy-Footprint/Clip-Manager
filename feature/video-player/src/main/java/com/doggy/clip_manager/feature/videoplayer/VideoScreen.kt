package com.doggy.clip_manager.feature.videoplayer

import android.os.Parcel
import android.view.Surface
import com.doggy.clip_manager.feature.videoplayer.engine.NativePlayer

internal class VideoScreen(val clockwiseDegrees: Int) {
    private var surface: Surface? = null
    private var player: NativePlayer? = null
    private var lent: Surface? = null

    fun appear(shown: Surface) {
        surface = shown
        lend()
    }

    fun disappear() {
        surface = null
        takeBack()
    }

    fun handTo(next: NativePlayer) {
        takeBack()
        player = next
        lend()
    }

    private fun lend() {
        val drawing = player ?: return
        val connection = surface?.withItsOwnConnection() ?: return
        drawing.setSurface(connection)
        lent?.release()
        lent = connection
    }

    private fun takeBack() {
        player?.setSurface(null)
        lent?.release()
        lent = null
    }
}

private fun Surface.withItsOwnConnection(): Surface? {
    val parcel = Parcel.obtain()
    try {
        writeToParcel(parcel, 0)
        parcel.setDataPosition(0)
        return Surface.CREATOR.createFromParcel(parcel)
    } finally {
        parcel.recycle()
    }
}
