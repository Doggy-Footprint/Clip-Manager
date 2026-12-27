package com.doggy.clip_manager.feature.audioplayer

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class AudioPlaybackService : MediaSessionService() {
    private val entryPoint by lazy { EntryPointAccessors.fromApplication(this, PlaybackServiceEntryPoint::class.java) }
    private val playback by lazy { entryPoint.playback() }
    private var session: MediaSession? = null

    private val endWhenEmpty = object : Player.Listener {
        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (timeline.isEmpty) stopSelf()
        }
    }

    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(FileNameTitleProvider(this))
        lifecycleScope.launch { entryPoint.floatingPlayer().follow(this@AudioPlaybackService) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val player = playback.player
        if (player == null) stopSelf(startId) else host(player)
        super.onStartCommand(intent, flags, startId)
        return START_NOT_STICKY
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (playback.player?.isPlaying != true) playback.close()
    }

    override fun onDestroy() {
        session?.run {
            player.removeListener(endWhenEmpty)
            release()
        }
        session = null
        NotificationManagerCompat.from(this).cancel(DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID)
        super.onDestroy()
    }

    private fun host(player: Player) {
        val current = session
        if (current?.player === player) return
        player.addListener(endWhenEmpty)
        if (current == null) {
            val builder = MediaSession.Builder(this, player)
            openApp()?.let(builder::setSessionActivity)
            session = builder.build().also(::addSession)
        } else {
            current.player.removeListener(endWhenEmpty)
            current.player = player
        }
    }

    private fun openApp(): PendingIntent? = packageManager.getLaunchIntentForPackage(packageName)?.let {
        PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}

@OptIn(UnstableApi::class)
private class FileNameTitleProvider(context: Context) : DefaultMediaNotificationProvider(context) {
    override fun getNotificationContentTitle(metadata: MediaMetadata): CharSequence? = metadata.title ?: metadata.displayTitle
}
