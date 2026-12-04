package com.doggy.clip_manager.feature.videoplayer

import android.media.AudioManager
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAudioManager

@Implements(AudioManager::class)
class ShadowSafeVolumeAudioManager : ShadowAudioManager() {
    @Implementation
    override fun setStreamVolume(streamType: Int, index: Int, flags: Int) {
        super.setStreamVolume(streamType, minOf(index, SAFE_VOLUME), flags)
    }

    companion object {
        const val SAFE_VOLUME = 10
    }
}
