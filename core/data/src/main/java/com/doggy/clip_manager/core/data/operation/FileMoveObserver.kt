package com.doggy.clip_manager.core.data.operation

import android.util.Log
import kotlinx.coroutines.CancellationException

fun interface FileMoveObserver {
    suspend fun onMoved(from: String, to: String)
}

internal suspend fun Set<FileMoveObserver>.report(from: String, to: String) = forEach { observer ->
    try {
        observer.onMoved(from, to)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("FileMoveObserver", "${observer.javaClass.name} failed to follow a move", e)
    }
}
