package com.doggy.clip_manager.feature.audioplayer

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.FileDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ExtractorsFactory
import com.doggy.clip_manager.core.model.FileOperationSource
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.random.Random

internal typealias Extract = suspend (FileOperationSource) -> File

private val MUSIC = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()

@OptIn(UnstableApi::class)
internal fun queuePlayer(context: Context, extract: Extract, random: Random = Random.Default): ExoPlayer {
    val extractors = DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true)
    val player = ExoPlayer.Builder(context)
        .setMediaSourceFactory(ArchiveAwareSourceFactory(DefaultMediaSourceFactory(context, extractors), extractors, extract))
        .setAudioAttributes(MUSIC, true)
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .setMaxSeekToPreviousPositionMs(Long.MAX_VALUE)
        .build()
    player.setShuffleOrder(DefaultShuffleOrder(0, random.nextLong()))
    player.addListener(QueueRules(player, random))
    return player
}

@OptIn(UnstableApi::class)
private class QueueRules(private val player: ExoPlayer, private val random: Random) : Player.Listener {
    private var played: List<String> = emptyList()
    private var loaded: Set<Any> = emptySet()

    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
        if (!shuffleModeEnabled) return
        played = played.takeLast(2)
        keepPlayedBeforeCurrent()
    }

    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
        if (reason != Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) return
        val now = timeline.itemUids()
        val edited = now.any(loaded::contains)
        loaded = now
        if (edited) return
        if (player.currentMediaItem?.mediaId != played.lastOrNull()) played = emptyList()
        if (player.shuffleModeEnabled) keepPlayedBeforeCurrent()
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        if (reason == Player.DISCONTINUITY_REASON_REMOVE) return
        val timeline = player.currentTimeline
        val wrapped = oldPosition.mediaItemIndex == timeline.getLastWindowIndex(true) &&
            newPosition.mediaItemIndex == timeline.getFirstWindowIndex(true) &&
            oldPosition.mediaItemIndex != newPosition.mediaItemIndex
        if (player.shuffleModeEnabled && wrapped) {
            played = emptyList()
            shuffleAfter(listOf(newPosition.mediaItemIndex))
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        mediaItem?.let { played = played - it.mediaId + it.mediaId }
        if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) return
        if (player.playerError != null) player.prepare()
        player.play()
    }

    private fun keepPlayedBeforeCurrent() {
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return
        val current = player.currentMediaItemIndex
        val ids = List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId }
        val head = played.map(ids::indexOf).filter { it >= 0 && it != current } + current
        if (timeline.playOrder(shuffled = true).take(head.size).toList() != head) shuffleAfter(head)
    }

    private fun shuffleAfter(head: List<Int>) {
        val rest = (0 until player.mediaItemCount).filter { it !in head }.shuffled(random)
        player.setShuffleOrder(DefaultShuffleOrder((head + rest).toIntArray(), random.nextLong()))
    }
}

@OptIn(UnstableApi::class)
private fun Timeline.itemUids(): Set<Any> = Timeline.Window().let { window -> (0 until windowCount).mapTo(HashSet()) { getWindow(it, window).uid } }

internal fun Timeline.playOrder(shuffled: Boolean): Sequence<Int> = generateSequence(getFirstWindowIndex(shuffled).takeIf { it != C.INDEX_UNSET }) { index ->
    getNextWindowIndex(index, Player.REPEAT_MODE_OFF, shuffled).takeIf { it != C.INDEX_UNSET }
}

@OptIn(UnstableApi::class)
private class ArchiveAwareSourceFactory(
    private val default: MediaSource.Factory,
    private val extractors: ExtractorsFactory,
    private val extract: Extract,
) : MediaSource.Factory by default {
    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val archived = mediaItem.localConfiguration?.tag as? FileOperationSource.Archived
            ?: return default.createMediaSource(mediaItem)
        val file = lazy { runBlocking { extract(archived) } }
        val dataSource = DataSource.Factory {
            ResolvingDataSource(FileDataSource()) { spec -> spec.withUri(Uri.fromFile(file.value)) }
        }
        return ProgressiveMediaSource.Factory(dataSource, extractors).createMediaSource(mediaItem)
    }
}
