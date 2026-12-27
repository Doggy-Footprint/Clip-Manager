package com.doggy.clip_manager.feature.audioplayer

import android.app.AppOpsManager
import android.content.Context
import android.os.Build
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject

internal class FloatingSwitch @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: AudioPlayerSettings,
) {
    val supported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O

    val allowed: Boolean get() = Settings.canDrawOverlays(context)

    val on: Flow<Boolean> = combine(settings.floating, permission()) { wanted, allowed -> wanted && allowed }.distinctUntilChanged()

    suspend fun turn(on: Boolean) = settings.setFloating(on)

    private fun permission(): Flow<Boolean> = callbackFlow {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val listener = AppOpsManager.OnOpChangedListener { _, _ -> trySend(allowed) }
        ops.startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, context.packageName, listener)
        send(allowed)
        awaitClose { ops.stopWatchingMode(listener) }
    }.conflate()
}
