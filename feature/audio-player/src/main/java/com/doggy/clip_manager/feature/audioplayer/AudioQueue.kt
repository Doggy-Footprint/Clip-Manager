package com.doggy.clip_manager.feature.audioplayer

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource

internal enum class RepeatMode(val playerMode: Int) {
    OFF(Player.REPEAT_MODE_OFF),
    ALL(Player.REPEAT_MODE_ALL),
    ONE(Player.REPEAT_MODE_ONE),
    ;

    fun next(): RepeatMode = entries[(ordinal + 1) % entries.size]

    companion object {
        fun of(playerMode: Int): RepeatMode = entries.first { it.playerMode == playerMode }
    }
}

internal fun ExtensionNavigator.queueAround(request: OpenRequest): List<OpenRequest> {
    fun walk(direction: Int) = generateSequence(1) { it + 1 }
        .map { adjacent(request, it * direction) }
        .takeWhile { it != null }
        .filterNotNull()
        .toList()
    return walk(-1).asReversed() + request + walk(1)
}

internal fun ExtensionNavigator.audioQueue(request: OpenRequest.File): List<OpenRequest.File> =
    queueAround(request).filterIsInstance<OpenRequest.File>()

internal val OpenRequest.File.mediaId: String
    get() = when (val source = source) {
        is FileOperationSource.Local -> source.file.absolutePath
        is FileOperationSource.Content -> source.uri
        is FileOperationSource.Archived -> "${source.archive.absolutePath}!/${source.path}"
    }

internal fun OpenRequest.File.mediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(mediaId)
    .setUri(playableUri(source))
    .setTag(source as? FileOperationSource.Archived)
    .setMediaMetadata(MediaMetadata.Builder().setDisplayTitle(source.name).build())
    .build()

private fun playableUri(source: FileOperationSource): Uri = when (source) {
    is FileOperationSource.Local -> Uri.fromFile(source.file)
    is FileOperationSource.Content -> Uri.parse(source.uri)
    is FileOperationSource.Archived -> Uri.fromFile(source.archive).buildUpon().fragment(source.path).build()
}

internal fun Player.show(queue: List<OpenRequest.File>, request: OpenRequest.File, saved: ResumePoint? = null) {
    val ids = queue.map { it.mediaId }
    val index = ids.indexOf(request.mediaId)
    when {
        List(mediaItemCount) { getMediaItemAt(it).mediaId } != ids -> {
            val resume = saved?.takeIf { mediaItemCount == 0 && it.mediaId == request.mediaId }
            resume?.let {
                setPlaybackSpeed(it.speed)
                repeatMode = it.repeat.playerMode
                shuffleModeEnabled = it.shuffle
            }
            setMediaItems(queue.map { it.mediaItem() }, index, resume?.positionMs ?: C.TIME_UNSET)
            prepare()
            playWhenReady = resume?.playing ?: true
        }
        currentMediaItemIndex != index -> seekTo(index, C.TIME_UNSET)
    }
}

internal class NavigatorFollowsPlayer(private val navigator: ExtensionNavigator) : Player.Listener {
    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val current = navigator.openState.current as? OpenRequest.File ?: return
        val queue = navigator.audioQueue(current)
        val target = queue.indexOfFirst { it.mediaId == mediaItem?.mediaId }
        val from = queue.indexOf(current)
        if (target >= 0 && target != from) navigator.openAdjacent(current, target - from)
    }
}
