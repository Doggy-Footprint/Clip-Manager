package com.doggy.clip_manager.ui

import android.media.AudioTrack
import android.os.SystemClock
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadows.ShadowAudioTrack

@Implements(AudioTrack::class)
class ShadowClockedAudioTrack : ShadowAudioTrack() {
    @RealObject
    private lateinit var track: AudioTrack

    private var playedFrames = 0L
    private var started = false
    private var sampledAtMs: Long? = null

    @Implementation
    override fun getPlaybackHeadPosition(): Int {
        val now = SystemClock.uptimeMillis()
        if (track.playState == AudioTrack.PLAYSTATE_PLAYING) started = true
        val draining = track.playState == AudioTrack.PLAYSTATE_PLAYING || (started && track.playState == AudioTrack.PLAYSTATE_STOPPED)
        val since = sampledAtMs
        if (draining && since != null) playedFrames += (now - since) * track.sampleRate / 1_000
        sampledAtMs = now
        playedFrames = minOf(playedFrames, super.getPlaybackHeadPosition().toLong())
        return playedFrames.toInt()
    }

    @Implementation
    override fun flush() {
        super.flush()
        playedFrames = 0
        started = false
    }
}
