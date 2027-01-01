package com.doggy.clip_manager.feature.cleanup

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role

@Composable
internal fun DuplicatesEntry(duplicates: DuplicatesState, compact: Boolean, onOpen: () -> Unit) {
    val gap = Modifier.fillMaxWidth().padding(top = dimensionResource(R.dimen.feature_cleanup_card_spacing))
    if (compact) {
        FilledTonalButton(onClick = onOpen, modifier = gap) { Text(stringResource(R.string.feature_cleanup_duplicates_title), maxLines = 1) }
        return
    }
    ListItem(
        headlineContent = { Text(stringResource(R.string.feature_cleanup_duplicates_find)) },
        supportingContent = {
            Text(
                if (duplicates.shown.isEmpty()) {
                    stringResource(R.string.feature_cleanup_duplicates_hint)
                } else {
                    stringResource(R.string.feature_cleanup_duplicates_summary, duplicates.shown.size, sizeText(duplicates.spareBytes))
                },
            )
        },
        leadingContent = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = gap.clip(MaterialTheme.shapes.large).clickable(role = Role.Button, onClick = onOpen),
    )
}
