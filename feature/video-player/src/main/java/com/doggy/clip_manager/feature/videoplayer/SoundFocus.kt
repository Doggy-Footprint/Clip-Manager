package com.doggy.clip_manager.feature.videoplayer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.audio.AudioFocusRequestCompat
import androidx.media3.common.audio.AudioManagerCompat
import androidx.media3.common.util.UnstableApi
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

private val MOVIE_SOUND = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()

internal enum class SoundEvent { LOST, LOST_FOR_NOW, REGAINED }

@OptIn(UnstableApi::class)
internal class SoundFocus @Inject constructor(@param:ApplicationContext private val context: Context) {
    private enum class Claim { NONE, HELD, INTERRUPTED }

    var onEvent: (SoundEvent) -> Unit = {}
    private var state = Claim.NONE
    private val audio = context.getSystemService(AudioManager::class.java)
    private val request = AudioFocusRequestCompat.Builder(AudioManagerCompat.AUDIOFOCUS_GAIN)
        .setAudioAttributes(MOVIE_SOUND)
        .setOnAudioFocusChangeListener(::focusChanged, Handler(Looper.getMainLooper()))
        .build()
    private val headphoneRemoval = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = onEvent(SoundEvent.LOST)
    }

    fun claim(): Boolean {
        if (state == Claim.HELD) return true
        if (AudioManagerCompat.requestAudioFocus(audio, request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            release()
            return false
        }
        if (state == Claim.NONE) {
            val onlySentByTheSystem = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            ContextCompat.registerReceiver(context, headphoneRemoval, onlySentByTheSystem, ContextCompat.RECEIVER_EXPORTED)
        }
        state = Claim.HELD
        return true
    }

    fun release() {
        if (state == Claim.NONE) return
        state = Claim.NONE
        context.unregisterReceiver(headphoneRemoval)
        AudioManagerCompat.abandonAudioFocusRequest(audio, request)
    }

    private fun focusChanged(change: Int) {
        if (state == Claim.NONE) return
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> onEvent(SoundEvent.LOST)
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                state = Claim.INTERRUPTED
                onEvent(SoundEvent.LOST_FOR_NOW)
            }
            AudioManager.AUDIOFOCUS_GAIN -> if (state == Claim.INTERRUPTED) {
                state = Claim.HELD
                onEvent(SoundEvent.REGAINED)
            }
        }
    }
}
