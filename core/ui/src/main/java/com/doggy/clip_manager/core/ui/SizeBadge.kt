package com.doggy.clip_manager.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource

@Composable
fun SizeBadge(
    bytes: Long,
    modifier: Modifier = Modifier,
    contentColor: Color = LocalContentColor.current,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
) {
    val size = formatSize(bytes)
    val unit = stringResource(
        when (size.unit) {
            SizeUnit.MB -> R.string.core_ui_size_unit_mb
            SizeUnit.GB -> R.string.core_ui_size_unit_gb
        },
    )
    Text(
        text = stringResource(R.string.core_ui_size_badge, size.value, unit),
        style = MaterialTheme.typography.labelMedium,
        color = contentColor,
        maxLines = 1,
        modifier = modifier
            .background(containerColor, RoundedCornerShape(dimensionResource(R.dimen.core_ui_size_badge_corner_radius)))
            .padding(
                horizontal = dimensionResource(R.dimen.core_ui_size_badge_padding_horizontal),
                vertical = dimensionResource(R.dimen.core_ui_size_badge_padding_vertical),
            ),
    )
}
