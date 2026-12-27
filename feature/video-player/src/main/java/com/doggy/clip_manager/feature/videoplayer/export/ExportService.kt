package com.doggy.clip_manager.feature.videoplayer.export

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.doggy.clip_manager.feature.videoplayer.R
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface ExportServiceEntryPoint {
    fun jobs(): ExportJobs
}

class ExportService : Service() {
    private val jobs by lazy { EntryPointAccessors.fromApplication(applicationContext, ExportServiceEntryPoint::class.java).jobs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watching: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        NotificationManagerCompat.from(this).createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(getString(R.string.feature_video_player_export_channel))
                .build(),
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) jobs.cancel()
        try {
            enterForeground(notificationOf(jobs.progress.value))
        } catch (e: IllegalStateException) {
            Log.w(TAG, WITHOUT_SERVICE, e)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        watching?.cancel()
        watching = scope.launch {
            jobs.progress.collect { progress ->
                if (progress == null) {
                    finish(startId)
                } else {
                    getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notificationOf(progress))
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        jobs.cancel()
        finish(startId)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun enterForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return startForeground(NOTIFICATION_ID, notification)
        val beforeAndroid15 = Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM
        val type = if (beforeAndroid15) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
        startForeground(NOTIFICATION_ID, notification, type)
    }

    private fun finish(startId: Int) {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    private fun notificationOf(progress: ExportProgress?): Notification {
        val title = progress?.let { getString(it.format.runningTitle) }
        val place = progress?.takeIf { it.total > 1 }?.let { getString(R.string.feature_video_player_export_place, it.done + 1, it.total) }
        val percent = ((progress?.fraction ?: 0f) * FULL_PROGRESS).toInt()
        val cancel = PendingIntent.getService(this, 0, Intent(this, ExportService::class.java).setAction(ACTION_CANCEL), PendingIntent.FLAG_IMMUTABLE)
        val open = packageManager.getLaunchIntentForPackage(packageName)
            ?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE) }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(progress?.name)
            .setSubText(place)
            .setProgress(FULL_PROGRESS, percent, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(0, getString(R.string.feature_video_player_cancel), cancel)
            .build()
    }

    companion object {
        private const val TAG = "ExportService"
        private const val WITHOUT_SERVICE = "the export runs without its foreground service"
        private const val CHANNEL_ID = "video_player_export"
        private const val NOTIFICATION_ID = 4272
        private const val FULL_PROGRESS = 100
        private const val ACTION_CANCEL = "com.doggy.clip_manager.feature.videoplayer.CANCEL_EXPORT"

        internal fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, ExportService::class.java))
            } catch (e: IllegalStateException) {
                Log.w(TAG, WITHOUT_SERVICE, e)
            }
        }
    }
}
