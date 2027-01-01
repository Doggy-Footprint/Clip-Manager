package com.doggy.clip_manager.feature.cleanup

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics

private const val SMALLEST_DRAWN_SHARE = 0.005f
private const val DARK_SURFACE_LUMINANCE = 0.5f

private val StorageType.color: Color
    @Composable get() = colorResource(if (MaterialTheme.colorScheme.surface.luminance() < DARK_SURFACE_LUMINANCE) darkColor else lightColor)

@Composable
internal fun sizeText(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)

@Composable
internal fun SpaceCard(report: StorageReport, compact: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.large)
            .padding(dimensionResource(if (compact) R.dimen.feature_cleanup_card_strip_padding else R.dimen.feature_cleanup_card_padding)),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_cleanup_card_spacing)),
    ) {
        Text(
            stringResource(R.string.feature_cleanup_stored, sizeText(report.totalBytes)),
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleMedium,
        )
        if (!compact) SpaceByType(report)
    }
}

@Composable
private fun SpaceByType(report: StorageReport) {
    TypeBar(report)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_cleanup_legend_spacing)),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_cleanup_legend_line_spacing)),
    ) {
        report.bytesByType.filterValues { it > 0 }.forEach { (type, bytes) -> TypeLegend(type, bytes) }
    }
}

@Composable
private fun TypeBar(report: StorageReport) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(dimensionResource(R.dimen.feature_cleanup_bar_height))
            .clip(CircleShape)
            .clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_cleanup_bar_gap)),
    ) {
        report.bytesByType.forEach { (type, bytes) ->
            val share = bytes.toFloat() / report.totalBytes
            if (share >= SMALLEST_DRAWN_SHARE) Box(Modifier.weight(share).fillMaxHeight().background(type.color))
        }
    }
}

@Composable
private fun TypeLegend(type: StorageType, bytes: Long) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_cleanup_legend_dot_gap)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(dimensionResource(R.dimen.feature_cleanup_legend_dot)).background(type.color, CircleShape))
        Text(
            stringResource(R.string.feature_cleanup_type_size, stringResource(type.label), sizeText(bytes)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
