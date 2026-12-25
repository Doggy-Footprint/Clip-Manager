package com.doggy.clip_manager.feature.audioplayer

import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.Bookmark
import java.io.File

internal data class TrackDetails(
    val alias: String? = null,
    val covers: List<File> = emptyList(),
    val hasCover: Boolean = false,
    val bookmarks: List<Bookmark> = emptyList(),
)

internal data class NowPlaying(
    val queue: List<OpenRequest.File>,
    val current: OpenRequest.File,
    val fingerprint: String?,
    val playback: PlaybackState,
    val canPrevious: Boolean,
    val canNext: Boolean,
    val repeat: RepeatMode,
    val shuffle: Boolean,
    val speed: Float,
    val metadata: MediaMetadata,
    val subtitleLine: String?,
    val details: TrackDetails,
) {
    val title: String get() = metadata.title.text() ?: current.source.name
}

internal fun Player.nowPlaying(
    queue: List<OpenRequest.File>,
    current: OpenRequest.File,
    fingerprint: String?,
    details: TrackDetails,
) = NowPlaying(
    queue = queue,
    current = current,
    fingerprint = fingerprint,
    playback = playback(),
    canPrevious = hasPreviousMediaItem(),
    canNext = hasNextMediaItem(),
    repeat = RepeatMode.of(repeatMode),
    shuffle = shuffleModeEnabled,
    speed = playbackParameters.speed,
    metadata = mediaMetadata,
    subtitleLine = currentCues.cues.mapNotNull { it.text.text() }.joinToString("\n").ifEmpty { null },
    details = details,
)
