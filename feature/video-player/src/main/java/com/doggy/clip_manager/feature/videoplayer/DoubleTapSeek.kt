package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics

internal const val DOUBLE_TAP_SEEK_MS = 10_000L
internal const val SEEK_FEEDBACK_MS = 700L

internal enum class DoubleTapZone { BACK, TOGGLE, FORWARD }

internal fun doubleTapZone(x: Float, width: Int): DoubleTapZone = when {
    x < width / 3f -> DoubleTapZone.BACK
    x > width * 2f / 3f -> DoubleTapZone.FORWARD
    else -> DoubleTapZone.TOGGLE
}

internal data class SeekFeedback(val forward: Boolean, val totalMs: Long)

internal fun SeekFeedback?.then(forward: Boolean): SeekFeedback =
    if (this?.forward == forward) copy(totalMs = totalMs + DOUBLE_TAP_SEEK_MS) else SeekFeedback(forward, DOUBLE_TAP_SEEK_MS)

internal fun Modifier.playerTapGestures(onTap: () -> Unit, onDoubleTap: (DoubleTapZone) -> Unit): Modifier = this
    .semantics(mergeDescendants = true) {
        onClick {
            onTap()
            true
        }
    }
    .pointerInput(Unit) {
        detectTapGestures(
            onTap = { onTap() },
            onDoubleTap = { offset -> onDoubleTap(doubleTapZone(offset.x, size.width)) },
        )
    }

@Composable
internal fun seekFeedbackText(feedback: SeekFeedback): String = stringResource(
    if (feedback.forward) R.string.feature_video_player_double_tap_forward else R.string.feature_video_player_double_tap_back,
    feedback.totalMs / 1_000L,
)

@Composable
internal fun PlayerBadge(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = colorResource(R.color.feature_video_player_content),
        modifier = modifier
            .background(colorResource(R.color.feature_video_player_scrim), CircleShape)
            .padding(dimensionResource(R.dimen.feature_video_player_seek_feedback_padding)),
    )
}
