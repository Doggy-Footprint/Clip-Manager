package com.doggy.clip_manager.feature.media_grid

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.ui.formatTime

@Composable
internal fun ResumeRow(resumable: ResumableCard, onOpen: () -> Unit, onHide: () -> Unit, modifier: Modifier = Modifier) {
    val card = resumable.card
    val title = cardTitle(card)
    val inset = dimensionResource(R.dimen.feature_media_grid_side_padding)
    val narrow = dimensionResource(R.dimen.feature_media_grid_image_cell_spacing)
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth().padding(horizontal = inset, vertical = narrow),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_media_grid_row_gap)),
            modifier = Modifier.clickable(role = Role.Button, onClick = onOpen).padding(start = inset, top = inset, end = narrow, bottom = inset),
        ) {
            PlayedPicture(
                card,
                title,
                resumable.played,
                CardLayout.LIST,
                Modifier.width(dimensionResource(R.dimen.feature_media_grid_resume_image_width)).height(dimensionResource(R.dimen.feature_media_grid_row_image_size)),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(
                        if (card.kind == MediaKind.AUDIO) R.string.feature_media_grid_resume_audio else R.string.feature_media_grid_resume_video,
                        formatTime(resumable.played.leftMs),
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            }
            IconButton(onClick = onHide) { Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.feature_media_grid_resume_hide)) }
        }
    }
}
