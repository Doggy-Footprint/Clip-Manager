package com.doggy.clip_manager.feature.videoplayer

import com.doggy.clip_manager.core.model.Bookmark
import com.doggy.clip_manager.core.model.ViewerBackground

internal fun skipTargetMs(positionMs: Long, deltaMs: Long, durationMs: Long): Long {
    return (positionMs + deltaMs).coerceIn(0L, maxOf(durationMs, 0L))
}

private const val RESUME_MARGIN_MS = 5_000L

internal fun resumePositionMs(lastPositionMs: Long?, durationMs: Long): Long {
    if (lastPositionMs == null || durationMs <= 0) return 0L
    val resumable = lastPositionMs >= RESUME_MARGIN_MS && lastPositionMs <= durationMs - RESUME_MARGIN_MS
    return if (resumable) lastPositionMs else 0L
}

internal fun shouldAutoHide(controlsVisible: Boolean, isPlaying: Boolean, isDragging: Boolean): Boolean {
    return controlsVisible && isPlaying && !isDragging
}

internal data class PlayerUiState(
    val title: String,
    val opened: Boolean,
    val videoAspectRatio: Float?,
    val aspectMode: AspectMode = AspectMode.FIT,
    val positionMs: Long,
    val durationMs: Long,
    val isPlaying: Boolean,
    val controlsVisible: Boolean,
    val sizeBytes: Long? = null,
    val isFavorite: Boolean = false,
    val bookmarks: List<Bookmark> = emptyList(),
    val metadataEnabled: Boolean = false,
    val canSeekBack: Boolean = false,
    val canSeekForward: Boolean = false,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val info: VideoInfo? = null,
    val tracks: TrackChoices = TrackChoices(),
    val subtitleText: String? = null,
    val subtitleLook: SubtitleLook = SubtitleLook(),
    val speed: Float = NORMAL_SPEED,
    val pictureInPicture: Boolean = false,
    val shuffle: Boolean = false,
    val abRepeat: AbRepeat = AbRepeat.Off,
    val groupPlace: GroupPlace? = null,
    val background: ViewerBackground = ViewerBackground.DARK_CHARCOAL,
)

internal data class GroupPlace(val number: Int, val count: Int)
