package com.doggy.clip_manager.feature.editor

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.feature.editor.engine.TimeRange

internal const val US_PER_MS = 1_000L

internal const val CLOSED_EDGE_PX = 1f

internal val visibleTouchArea: (LayoutCoordinates) -> Rect = { slider ->
    val root = slider.findRootCoordinates()
    val visible = root.localBoundingBoxOf(slider)
    val laidOut = root.localBoundingBoxOf(slider, clipBounds = false)
    val touchableFarEdges = Offset(
        if (visible.right == laidOut.right) CLOSED_EDGE_PX else 0f,
        if (visible.bottom == laidOut.bottom) CLOSED_EDGE_PX else 0f,
    )
    Rect(slider.localPositionOf(root, visible.topLeft), slider.localPositionOf(root, visible.bottomRight + touchableFarEdges))
}

internal fun TimeRange.toSliderRange(): ClosedFloatingPointRange<Float> =
    (startUs / US_PER_MS).toFloat()..(endUs / US_PER_MS).toFloat()

internal fun sliderBounds(durationUs: Long): ClosedFloatingPointRange<Float> =
    0f..maxOf((durationUs / US_PER_MS).toFloat(), 1f)

@Composable
internal fun LabelledSlider(
    labelRes: Int,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    contentColor: androidx.compose.ui.graphics.Color,
    onChange: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(labelRes), color = contentColor, style = MaterialTheme.typography.bodySmall)
        Slider(value = value, valueRange = range, onValueChange = onChange, modifier = Modifier.weight(1f).systemGestureExclusion(visibleTouchArea))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorRangeSlider(
    range: TimeRange,
    durationUs: Long,
    enabled: Boolean,
    onRangeChange: (startUs: Long, endUs: Long) -> Unit,
) {
    RangeSlider(
        value = range.toSliderRange(),
        valueRange = sliderBounds(durationUs),
        enabled = enabled,
        onValueChange = { value -> onRangeChange(value.start.toLong() * US_PER_MS, value.endInclusive.toLong() * US_PER_MS) },
        modifier = Modifier.fillMaxWidth().systemGestureExclusion(visibleTouchArea),
    )
}
