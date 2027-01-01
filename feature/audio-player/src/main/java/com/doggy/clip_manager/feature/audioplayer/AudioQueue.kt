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

internal fun OpenRequest.File.mediaItem(details: TrackDetails = TrackDetails(), voiceCover: ByteArray? = null): MediaItem = MediaItem.Builder()
    .setMediaId(mediaId)
    .setUri(playableUri(source))
    .setTag(source as? FileOperationSource.Archived)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setDisplayTitle(source.name)
            .setTitle(details.alias)
            .setArtworkUri(details.covers.firstOrNull()?.let(Uri::fromFile))
            .setArtworkData(voiceCover.takeIf { details.covers.isEmpty() }, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
            .build(),
    )
    .build()

private fun playableUri(source: FileOperationSource): Uri = when (source) {
    is FileOperationSource.Local -> Uri.fromFile(source.file)
    is FileOperationSource.Content -> Uri.parse(source.uri)
    is FileOperationSource.Archived -> Uri.fromFile(source.archive).buildUpon().fragment(source.path).build()
}

internal fun List<OpenRequest>.workOf(track: OpenRequest.File): OpenRequest.File? {
    val archive = (track.source as? FileOperationSource.Archived)?.archive ?: return null
    return filterIsInstance<OpenRequest.File>().firstOrNull { it.isWork && (it.source as? FileOperationSource.Local)?.file == archive }
}

internal fun List<OpenRequest.File>.moved(track: OpenRequest.File, to: Int): List<OpenRequest.File> =
    (this - track).toMutableList().apply { add(to, track) }

internal fun Player.indexOf(track: OpenRequest.File): Int =
    (0 until mediaItemCount).firstOrNull { getMediaItemAt(it).mediaId == track.mediaId } ?: C.INDEX_UNSET

internal fun Player.tracksInPlayOrder(queue: List<OpenRequest.File>): List<OpenRequest.File> {
    val byId = queue.associateBy { it.mediaId }
    return currentTimeline.playOrder(shuffleModeEnabled).mapNotNull { byId[getMediaItemAt(it).mediaId] }.distinct().toList()
}

internal fun Player.withoutRepeatingOne(change: Player.() -> Unit) {
    val chosen = repeatMode
    if (chosen == Player.REPEAT_MODE_ONE) repeatMode = Player.REPEAT_MODE_OFF
    change()
    repeatMode = chosen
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
