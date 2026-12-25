package com.doggy.clip_manager.feature.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RangeSlider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import com.doggy.clip_manager.feature.editor.engine.TimeRange

internal const val TRIM_FRAME_TAG = "editorTrimFrame"

private const val BOUNDS_PER_BAR_HEIGHT = 2

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrimBar(
    path: String?,
    range: TimeRange,
    durationUs: Long,
    onRangeChange: (startUs: Long, endUs: Long) -> Unit,
) {
    val source = LocalTrimFrames.current
    val boundsPx = with(LocalDensity.current) { dimensionResource(R.dimen.feature_editor_trim_height).roundToPx() } * BOUNDS_PER_BAR_HEIGHT
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val count = trimFrameCount(maxWidth.value, dimensionResource(R.dimen.feature_editor_trim_frame_width).value)
        val frames by produceState(emptyList<Bitmap?>(), source, path, durationUs, count, boundsPx) {
            value = emptyList()
            if (path != null && durationUs > 0L) {
                source.load(TrimFrameRequest(path, durationUs, count, boundsPx)).collect { value += it }
            }
        }
        RangeSlider(
            value = range.toSliderRange(),
            valueRange = sliderBounds(durationUs),
            enabled = durationUs > 0L,
            onValueChange = { value -> onRangeChange(value.start.toLong() * US_PER_MS, value.endInclusive.toLong() * US_PER_MS) },
            startThumb = { TrimHandle() },
            endThumb = { TrimHandle() },
            track = { Filmstrip(frames, count, Modifier.trimWindow(range, durationUs)) },
            modifier = Modifier.fillMaxWidth().systemGestureExclusion(visibleTouchArea),
        )
    }
}

@Composable
private fun Filmstrip(frames: List<Bitmap?>, count: Int, modifier: Modifier) {
    val placeholder = colorResource(R.color.feature_editor_trim_placeholder)
    Row(
        modifier
            .fillMaxWidth()
            .height(dimensionResource(R.dimen.feature_editor_trim_height)),
    ) {
        repeat(count) { index ->
            Box(Modifier.weight(1f).fillMaxHeight().background(placeholder)) {
                frames.getOrNull(index)?.let { frame ->
                    Image(
                        bitmap = remember(frame) { frame.asImageBitmap() },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().testTag(TRIM_FRAME_TAG),
                    )
                }
            }
        }
    }
}

@Composable
private fun Modifier.trimWindow(range: TimeRange, durationUs: Long): Modifier {
    val outside = colorResource(R.color.feature_editor_trim_outside)
    val border = colorResource(R.color.feature_editor_trim_handle)
    val stroke = dimensionResource(R.dimen.feature_editor_trim_stroke)
    val fullUs = durationUs.coerceAtLeast(1L).toFloat()
    return clip(RoundedCornerShape(dimensionResource(R.dimen.feature_editor_trim_corner))).drawWithContent {
        drawContent()
        val startX = size.width * range.startUs / fullUs
        val endX = size.width * range.endUs / fullUs
        drawRect(outside, size = Size(startX, size.height))
        drawRect(outside, topLeft = Offset(endX, 0f), size = Size(size.width - endX, size.height))
        val inset = stroke.toPx() / 2
        drawRect(
            color = border,
            topLeft = Offset(startX, inset),
            size = Size(endX - startX, size.height - 2 * inset),
            style = Stroke(stroke.toPx()),
        )
    }
}

@Composable
private fun TrimHandle() {
    Box(
        Modifier
            .size(dimensionResource(R.dimen.feature_editor_trim_handle_width), dimensionResource(R.dimen.feature_editor_trim_height))
            .background(
                colorResource(R.color.feature_editor_trim_handle),
                RoundedCornerShape(dimensionResource(R.dimen.feature_editor_trim_corner)),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(dimensionResource(R.dimen.feature_editor_trim_stroke), dimensionResource(R.dimen.feature_editor_trim_grip_height))
                .background(colorResource(R.color.feature_editor_trim_grip)),
        )
    }
}
