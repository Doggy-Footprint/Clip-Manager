package com.doggy.clip_manager.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.style.TextOverflow

/** Media-agnostic viewer header: title, then [badges] right after it, then [actions] pinned to the end. */
@Composable
fun ViewerTopBar(
    title: String,
    badges: @Composable RowScope.() -> Unit,
    actions: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    contentColor: Color = LocalContentColor.current,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(horizontal = dimensionResource(R.dimen.core_ui_viewer_top_bar_title_padding_horizontal)),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.core_ui_viewer_top_bar_badge_spacing)),
                verticalAlignment = Alignment.CenterVertically,
                content = badges,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}
