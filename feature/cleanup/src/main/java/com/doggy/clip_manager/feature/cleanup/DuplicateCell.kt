package com.doggy.clip_manager.feature.cleanup

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow

@Composable
internal fun DuplicateCell(
    copy: FileCopy,
    choice: GroupChoice,
    folder: String,
    compact: Boolean,
    open: Boolean,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
) {
    val marked = choice.isMarked(copy)
    val color = when {
        marked -> MaterialTheme.colorScheme.secondaryContainer
        open -> MaterialTheme.colorScheme.surfaceVariant
        else -> Color.Transparent
    }
    val place = folder.ifEmpty { stringResource(R.string.feature_cleanup_top_folder) }
    val advice = when {
        choice.isLastKept(copy) -> stringResource(R.string.feature_cleanup_last_kept)
        copy == choice.suggested -> stringResource(R.string.feature_cleanup_suggested)
        else -> null
    }
    val checkbox = @Composable {
        val description = stringResource(R.string.feature_cleanup_mark, copy.file.name, place)
        Checkbox(
            checked = marked,
            onCheckedChange = { onToggle() },
            enabled = !choice.isLastKept(copy),
            modifier = Modifier.semantics { contentDescription = description },
        )
    }
    if (compact) {
        StripCell(copy, place, advice, color, onOpen, checkbox)
    } else {
        ListItem(
            headlineContent = { Text(copy.file.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis) },
            supportingContent = {
                Column {
                    Text(place, maxLines = 1, overflow = TextOverflow.StartEllipsis)
                    Text(dateText(copy.modifiedMillis), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    advice?.let { Advice(it) }
                }
            },
            leadingContent = { FilePicture(copy.file) },
            trailingContent = checkbox,
            colors = ListItemDefaults.colors(containerColor = color),
            modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable(onClick = onOpen),
        )
    }
}

@Composable
private fun StripCell(copy: FileCopy, place: String, advice: String?, color: Color, onOpen: () -> Unit, checkbox: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(color)
            .clickable(onClick = onOpen)
            .padding(dimensionResource(R.dimen.feature_cleanup_strip_padding)),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            FilePicture(copy.file)
            checkbox()
        }
        Text(copy.file.name, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            place,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.StartEllipsis,
        )
        advice?.let { Advice(it) }
    }
}

@Composable
private fun Advice(text: String) = Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
