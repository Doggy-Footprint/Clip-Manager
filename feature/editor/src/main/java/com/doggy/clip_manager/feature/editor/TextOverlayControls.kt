package com.doggy.clip_manager.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.feature.editor.engine.TextOverlay

@Composable
internal fun TextOverlayControls(
    overlay: TextOverlay,
    contentColor: androidx.compose.ui.graphics.Color,
    onChange: (TextOverlay) -> Unit,
) {
    OutlinedTextField(
        value = overlay.text,
        onValueChange = { onChange(overlay.copy(text = it)) },
        label = { Text(stringResource(R.string.feature_editor_text_label)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    LabelledSlider(R.string.feature_editor_font_size, overlay.style.fontSizePt, MIN_FONT_SIZE_PT..MAX_FONT_SIZE_PT, contentColor) {
        onChange(overlay.copy(style = overlay.style.copy(fontSizePt = it)))
    }
    LabelledSlider(R.string.feature_editor_position_x, overlay.style.positionX, 0f..1f, contentColor) {
        onChange(overlay.copy(style = overlay.style.copy(positionX = it)))
    }
    LabelledSlider(R.string.feature_editor_position_y, overlay.style.positionY, 0f..1f, contentColor) {
        onChange(overlay.copy(style = overlay.style.copy(positionY = it)))
    }
    Text(stringResource(R.string.feature_editor_text_color), color = contentColor, style = MaterialTheme.typography.bodySmall)
    Row(horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_editor_swatch_spacing))) {
        TEXT_PALETTE.forEachIndexed { index, colorArgb ->
            ColorSwatch(
                color = Color(colorArgb),
                selected = colorArgb == overlay.style.colorArgb,
                contentDescription = stringResource(R.string.feature_editor_swatch_color, index + 1),
                onClick = { onChange(overlay.copy(style = overlay.style.copy(colorArgb = colorArgb))) },
            )
        }
    }
    Text(stringResource(R.string.feature_editor_text_background), color = contentColor, style = MaterialTheme.typography.bodySmall)
    Row(horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_editor_swatch_spacing))) {
        ColorSwatch(
            color = null,
            selected = overlay.style.backgroundArgb == null,
            contentDescription = stringResource(R.string.feature_editor_background_none),
            onClick = { onChange(overlay.copy(style = overlay.style.copy(backgroundArgb = null))) },
        )
        TEXT_PALETTE.forEachIndexed { index, colorArgb ->
            val backgroundArgb = backgroundOf(colorArgb)
            ColorSwatch(
                color = Color(backgroundArgb),
                selected = backgroundArgb == overlay.style.backgroundArgb,
                contentDescription = stringResource(R.string.feature_editor_swatch_background, index + 1),
                onClick = { onChange(overlay.copy(style = overlay.style.copy(backgroundArgb = backgroundArgb))) },
            )
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_editor_overlay_padding_horizontal))) {
        Text(stringResource(R.string.feature_editor_text_align), color = contentColor, style = MaterialTheme.typography.bodySmall)
        FilterChip(
            selected = overlay.style.centerAligned,
            onClick = { onChange(overlay.copy(style = overlay.style.copy(centerAligned = true))) },
            label = { Text(stringResource(R.string.feature_editor_align_center)) },
        )
        FilterChip(
            selected = !overlay.style.centerAligned,
            onClick = { onChange(overlay.copy(style = overlay.style.copy(centerAligned = false))) },
            label = { Text(stringResource(R.string.feature_editor_align_left)) },
        )
    }
}

@Composable
private fun ColorSwatch(
    color: Color?,
    selected: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val size = dimensionResource(R.dimen.feature_editor_swatch_size)
    val borderWidth = dimensionResource(
        if (selected) R.dimen.feature_editor_swatch_border_width_selected else R.dimen.feature_editor_swatch_border_width,
    )
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else colorResource(R.color.feature_editor_swatch_border)
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .let { if (color != null) it.background(color) else it }
            .border(borderWidth, borderColor, CircleShape)
            .clickable(onClickLabel = contentDescription, onClick = onClick),
    )
}

private const val MIN_FONT_SIZE_PT = 8f
private const val MAX_FONT_SIZE_PT = 96f
