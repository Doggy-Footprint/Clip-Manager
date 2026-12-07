package com.doggy.clip_manager.feature.videoplayer.engine

enum class TrackKind { AUDIO, SUBTITLE }

data class MediaTrack(
    val streamIndex: Int,
    val kind: TrackKind,
    val language: String?,
    val title: String?,
    val playable: Boolean,
    val isDefault: Boolean = false,
    val forced: Boolean = false,
)

private const val ID_FIELDS = 5
private const val LABEL_FIELDS = 2
private const val NATIVE_AUDIO = 0

internal fun mediaTracks(ids: IntArray?, labels: Array<String>?): List<MediaTrack> {
    if (ids == null || labels == null) return emptyList()
    val count = minOf(ids.size / ID_FIELDS, labels.size / LABEL_FIELDS)
    return List(count) { i ->
        val id = i * ID_FIELDS
        val label = i * LABEL_FIELDS
        MediaTrack(
            streamIndex = ids[id],
            kind = if (ids[id + 1] == NATIVE_AUDIO) TrackKind.AUDIO else TrackKind.SUBTITLE,
            language = labels[label].ifEmpty { null },
            title = labels[label + 1].ifEmpty { null },
            playable = ids[id + 2] != 0,
            isDefault = ids[id + 3] != 0,
            forced = ids[id + 4] != 0,
        )
    }
}
