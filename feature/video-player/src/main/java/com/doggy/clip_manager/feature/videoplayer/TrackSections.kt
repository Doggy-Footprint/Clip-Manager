package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.feature.videoplayer.engine.MediaTrack

@Composable
internal fun AudioTrackSection(choices: TrackChoices, onSelect: (streamIndex: Int) -> Unit) {
    if (choices.audio.isEmpty()) return
    SectionTitle(R.string.feature_video_player_audio_title)
    Column(Modifier.selectableGroup()) {
        choices.audio.forEachIndexed { i, track ->
            TrackRow(track, i + 1, selected = track.streamIndex == choices.selectedAudio) { onSelect(track.streamIndex) }
        }
    }
}

@Composable
internal fun SubtitleSection(choices: TrackChoices, onSelect: (SubtitleChoice) -> Unit) {
    val nothingToShow = choices.externalSubtitles.isEmpty() && choices.subtitles.isEmpty()
    SectionTitle(R.string.feature_video_player_subtitles_title)
    Column(Modifier.selectableGroup()) {
        ChoiceRow(
            title = stringResource(R.string.feature_video_player_subtitles_off),
            summary = if (nothingToShow) stringResource(R.string.feature_video_player_subtitles_none) else null,
            selected = choices.subtitle == SubtitleChoice.Off,
        ) { onSelect(SubtitleChoice.Off) }
        choices.externalSubtitles.forEach { fileName ->
            val choice = SubtitleChoice.External(fileName)
            ChoiceRow(
                title = fileName,
                summary = stringResource(R.string.feature_video_player_subtitles_external),
                selected = choices.subtitle == choice,
            ) { onSelect(choice) }
        }
        choices.subtitles.forEachIndexed { i, track ->
            val choice = SubtitleChoice.Embedded(track.streamIndex)
            TrackRow(track, i + 1, selected = choices.subtitle == choice) { onSelect(choice) }
        }
    }
}

@Composable
private fun TrackRow(track: MediaTrack, number: Int, selected: Boolean, onClick: () -> Unit) {
    ChoiceRow(
        title = trackLabel(track, number),
        summary = if (track.playable) null else stringResource(R.string.feature_video_player_track_unsupported),
        selected = selected,
        enabled = track.playable,
        onClick = onClick,
    )
}
