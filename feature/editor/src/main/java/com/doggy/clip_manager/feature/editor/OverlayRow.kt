package com.doggy.clip_manager.feature.editor

import android.content.ClipData
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.draganddrop.DragAndDropSourceScope
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.doggy.clip_manager.feature.editor.engine.ImageOverlay
import com.doggy.clip_manager.feature.editor.engine.OverlaySpec
import com.doggy.clip_manager.feature.editor.engine.TextOverlay
import com.doggy.clip_manager.core.ui.formatTime

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OverlayRow(
    overlay: OverlaySpec,
    selected: Boolean,
    contentColor: androidx.compose.ui.graphics.Color,
    onSelect: () -> Unit,
    onRemove: () -> Unit,
) {
    val dragDecorationColor = colorResource(R.color.feature_editor_drag_decoration)
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    Row(
        Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester)
            .dragAndDropSource(
                drawDragDecoration = { drawRect(dragDecorationColor) },
                block = overlayRowDragBlock(overlay.id, bringIntoViewRequester),
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onSelect, modifier = Modifier.weight(1f)) {
            Text(
                text = overlayLabel(overlay),
                color = if (selected) MaterialTheme.colorScheme.primary else contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(onClick = onRemove) { Text(stringResource(R.string.feature_editor_remove)) }
    }
}

private const val OVERLAY_DRAG_LABEL = "overlay_id"

@OptIn(ExperimentalFoundationApi::class)
private fun overlayRowDragBlock(
    overlayId: String,
    bringIntoViewRequester: BringIntoViewRequester,
): suspend DragAndDropSourceScope.() -> Unit = {
    while (true) {
        val longPressed = awaitPointerEventScope {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val downPosition = down.position
            try {
                withTimeout(viewConfiguration.longPressTimeoutMillis) {
                    var stillPressed = true
                    while (stillPressed) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        stillPressed = change != null &&
                            change.pressed &&
                            (change.position - downPosition).getDistance() <= viewConfiguration.touchSlop
                    }
                }
                false
            } catch (timeout: PointerEventTimeoutCancellationException) {
                true
            }
        }
        if (longPressed) {
            bringIntoViewRequester.bringIntoView()
            startTransfer(DragAndDropTransferData(clipData = ClipData.newPlainText(OVERLAY_DRAG_LABEL, overlayId)))
        }
    }
}

@Composable
private fun overlayLabel(overlay: OverlaySpec): String = when (overlay) {
    is TextOverlay -> stringResource(
        R.string.feature_editor_text_item,
        overlay.text.ifBlank { stringResource(R.string.feature_editor_text_placeholder) },
        formatTime(overlay.range.startUs / US_PER_MS),
        formatTime(overlay.range.endUs / US_PER_MS),
    )
    is ImageOverlay -> stringResource(
        R.string.feature_editor_image_item,
        formatTime(overlay.range.startUs / US_PER_MS),
        formatTime(overlay.range.endUs / US_PER_MS),
    )
}
