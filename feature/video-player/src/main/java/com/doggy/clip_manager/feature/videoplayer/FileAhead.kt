package com.doggy.clip_manager.feature.videoplayer

import com.doggy.clip_manager.feature.videoplayer.engine.NativePlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class FileAhead(private val scope: CoroutineScope) {
    private var path: String? = null
    private var opening: Job? = null
    private var ready: NativePlayer? = null

    fun prepare(path: String) {
        if (path == this.path) return
        drop()
        this.path = path
        opening = scope.launch { ready = openPlayer(path) }
    }

    suspend fun take(path: String): NativePlayer? {
        if (path != this.path) drop()
        opening?.join()
        val taken = ready
        ready = null
        drop()
        return taken
    }

    fun drop() {
        opening?.cancel()
        opening = null
        ready?.release()
        ready = null
        path = null
    }
}

internal suspend fun openPlayer(path: String): NativePlayer? {
    val player = NativePlayer()
    try {
        return player.takeIf { withContext(Dispatchers.IO) { it.open(path) } }
    } catch (e: CancellationException) {
        player.release()
        throw e
    }
}
