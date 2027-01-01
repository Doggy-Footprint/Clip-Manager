package com.doggy.clip_manager.core.operation

import android.app.ActivityManager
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
internal interface TransferServiceEntryPoint {
    fun watch(): TransferWatch
}

class TransferService : Service() {
    private val watch by lazy { EntryPointAccessors.fromApplication(applicationContext, TransferServiceEntryPoint::class.java).watch() }
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var following: Job? = null
    private var lastStartId = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        NotificationManagerCompat.from(this).createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(getString(R.string.core_operation_channel))
                .build(),
        )
        notifications.cancel(RESULT_ID)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        if (intent?.action == ACTION_CANCEL) watch.cancel()
        try {
            enterForeground(notificationOf(watch.status.value))
        } catch (e: IllegalStateException) {
            Log.w(TAG, WITHOUT_SERVICE, e)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (following == null) following = scope.launch { watch.status.collect(::follow) }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) = finish()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun follow(status: TransferStatus?) {
        when (status) {
            is TransferStatus.Running, is TransferStatus.NeedsAnswer -> notifications.notify(ONGOING_ID, notificationOf(status))
            is TransferStatus.Ended -> {
                if (!appIsOnScreen()) notifications.notify(RESULT_ID, notificationOf(status))
                finish()
            }
            null -> finish()
        }
    }

    private fun appIsOnScreen(): Boolean {
        val process = ActivityManager.RunningAppProcessInfo().also(ActivityManager::getMyMemoryState)
        return process.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    private fun enterForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return startForeground(ONGOING_ID, notification)
        startForeground(ONGOING_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    private fun finish() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf(lastStartId)
    }

    private fun notificationOf(status: TransferStatus?): Notification {
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE) }
        val builder = NotificationCompat.Builder(this, CHANNEL_ID).setOnlyAlertOnce(true).setContentIntent(open)
        when (status) {
            is TransferStatus.Running -> builder.showRunning(status)
            is TransferStatus.NeedsAnswer -> builder
                .setSmallIcon(android.R.drawable.stat_sys_warning)
                .setContentTitle(getString(R.string.core_operation_needs_answer))
                .setContentText(getString(R.string.core_operation_open_to_answer))
                .setSubText(status.kind.title)
                .setOngoing(true)
            is TransferStatus.Ended -> {
                val text = status.message ?: status.kind.finished
                builder
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle(getString(R.string.core_operation_channel))
                    .setContentText(text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setAutoCancel(true)
            }
            null -> builder.setSmallIcon(android.R.drawable.stat_sys_download_done).setContentTitle(getString(R.string.core_operation_preparing))
        }
        return builder.build()
    }

    private fun NotificationCompat.Builder.showRunning(status: TransferStatus.Running) {
        val percent = status.progress.percent()
        val details = listOfNotNull(
            percent?.let { getString(R.string.core_operation_percent, it) },
            status.pace?.secondsLeft?.let(resources::timeLeft),
        )
        setSmallIcon(android.R.drawable.stat_sys_download)
        setContentTitle(status.kind.title)
        setContentText(status.progress.currentName)
        setSubText(details.joinToString(SEPARATOR).ifEmpty { null })
        setProgress(FULL_PROGRESS, percent ?: 0, percent == null)
        setOngoing(true)
        if (status.kind.cancellable) addAction(0, getString(R.string.core_operation_cancel), cancelIntent())
    }

    private fun cancelIntent(): PendingIntent =
        PendingIntent.getService(this, 0, Intent(this, TransferService::class.java).setAction(ACTION_CANCEL), PendingIntent.FLAG_IMMUTABLE)

    internal companion object {
        const val ONGOING_ID = 4273
        const val RESULT_ID = 4274
        private const val TAG = "TransferService"
        private const val WITHOUT_SERVICE = "the transfer runs without its foreground service"
        private const val CHANNEL_ID = "file_transfers"
        private const val FULL_PROGRESS = 100
        private const val ACTION_CANCEL = "com.doggy.clip_manager.core.operation.CANCEL_TRANSFER"

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, TransferService::class.java))
            } catch (e: IllegalStateException) {
                Log.w(TAG, WITHOUT_SERVICE, e)
            }
        }
    }
}
