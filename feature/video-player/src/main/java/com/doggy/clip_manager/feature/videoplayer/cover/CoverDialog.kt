package com.doggy.clip_manager.feature.videoplayer.cover

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.window.DialogProperties
import com.doggy.clip_manager.core.ui.formatTime
import com.doggy.clip_manager.feature.videoplayer.R
import com.doggy.clip_manager.feature.videoplayer.TimelinePlayer
import com.doggy.clip_manager.feature.videoplayer.export.failureText
import java.io.File

@Composable
internal fun VideoCoverDialog(playback: TimelinePlayer, covers: CoverViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val wasPlaying = remember { playback.isPlaying }
    val close = {
        covers.close()
        if (wasPlaying) playback.play()
        onDismiss()
    }
    LaunchedEffect(covers) {
        playback.pause()
        val shown = playback.shownFrame()
        val fingerprint = shown?.file?.fingerprint
        if (fingerprint == null) {
            close()
        } else {
            covers.begin(CoverMoment(File(shown.file.path), fingerprint, shown.positionMs, shown.file.durationMs, playback.clipInShownFile()))
        }
    }
    val moment = covers.moment ?: return
    val step = covers.step
    LaunchedEffect(step) {
        if (step !is CoverStep.Finished) return@LaunchedEffect
        val message = if (step.cover == null) R.string.feature_video_player_cover_removed else R.string.feature_video_player_cover_applied
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        close()
    }
    CoverDialog(moment, step, covers.hasCover, CoverActions(covers::make, covers::chooseAgain, covers::apply, covers::removeCover, close))
}

internal class CoverActions(
    val onMake: (CoverChoice) -> Unit = {},
    val onChooseAgain: () -> Unit = {},
    val onApply: () -> Unit = {},
    val onRemove: () -> Unit = {},
    val onClose: () -> Unit = {},
)

@Composable
internal fun CoverDialog(moment: CoverMoment, step: CoverStep, hasCover: Boolean, actions: CoverActions) {
    AlertDialog(
        onDismissRequest = actions.onClose,
        properties = DialogProperties(dismissOnClickOutside = step == CoverStep.Choosing),
        title = { Text(stringResource(titleOf(step))) },
        text = {
            when (step) {
                CoverStep.Choosing -> CoverChoices(moment, hasCover, actions)
                is CoverStep.Making -> LinearProgressIndicator(progress = { step.progress }, modifier = Modifier.fillMaxWidth())
                is CoverStep.Preview -> CoverPreview(step.draft)
                is CoverStep.Failed -> Text(stringResource(step.reason.failureText(R.string.feature_video_player_export_no_picture)))
                is CoverStep.Finished -> Unit
            }
        },
        confirmButton = {
            if (step is CoverStep.Preview) {
                TextButton(onClick = actions.onApply, enabled = !step.saving) { Text(stringResource(R.string.feature_video_player_cover_apply)) }
            }
        },
        dismissButton = {
            TextButton(onClick = if (step is CoverStep.Making) actions.onChooseAgain else actions.onClose) {
                Text(stringResource(R.string.feature_video_player_cancel))
            }
            if (step is CoverStep.Preview || step is CoverStep.Failed) {
                TextButton(onClick = actions.onChooseAgain) { Text(stringResource(R.string.feature_video_player_cover_again)) }
            }
        },
    )
}

private fun titleOf(step: CoverStep): Int = when (step) {
    is CoverStep.Making -> R.string.feature_video_player_cover_making
    is CoverStep.Preview -> R.string.feature_video_player_cover_preview
    else -> R.string.feature_video_player_cover_title
}

@Composable
private fun CoverChoices(moment: CoverMoment, hasCover: Boolean, actions: CoverActions) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        CoverRow(stringResource(R.string.feature_video_player_cover_frame), formatTime(moment.positionMs)) {
            actions.onMake(CoverChoice.ShownFrame)
        }
        for (seconds in listOf(SHORT_COVER_SECONDS, LONG_COVER_SECONDS)) {
            CoverRow(
                stringResource(R.string.feature_video_player_cover_seconds, seconds),
                stringResource(R.string.feature_video_player_cover_from_here),
            ) { actions.onMake(CoverChoice.SecondsFromHere(seconds)) }
        }
        if (moment.range != null) {
            CoverRow(
                stringResource(R.string.feature_video_player_cover_range),
                stringResource(R.string.feature_video_player_cover_range_summary, LONGEST_COVER_SECONDS),
            ) { actions.onMake(CoverChoice.RepeatedRange) }
        }
        if (hasCover) CoverRow(stringResource(R.string.feature_video_player_cover_remove), summary = null, actions.onRemove)
    }
}

@Composable
private fun CoverRow(title: String, summary: String?, onClick: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = dimensionResource(R.dimen.feature_video_player_cover_row_height)),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        if (summary != null) Text(summary, style = MaterialTheme.typography.bodySmall)
    }
}
