package com.doggy.clip_manager.core.data.operation

import android.util.Log
import kotlinx.coroutines.CancellationException

fun interface FileMoveObserver {
    suspend fun onMoved(from: String, to: String)
}

internal suspend fun Set<FileMoveObserver>.report(from: String, to: String) = forEach { observer ->
    followUp(observer.javaClass.name) { observer.onMoved(from, to) }
}

internal suspend fun followUp(follower: String, step: suspend () -> Unit) {
    try {
        step()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("FileMoveObserver", "$follower failed to follow a file operation", e)
    }
}
