package com.doggy.clip_manager.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.media3.common.util.UnstableApi
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.ui.formatTime
import com.doggy.clip_manager.feature.editor.engine.EditPlanner
import com.doggy.clip_manager.feature.editor.engine.EditService
import com.doggy.clip_manager.feature.editor.engine.EditState
import com.doggy.clip_manager.feature.editor.engine.FrameMode
import com.doggy.clip_manager.feature.editor.engine.OverlaySpec
import com.doggy.clip_manager.feature.editor.engine.SlowState
import com.doggy.clip_manager.feature.editor.engine.SourceVerdict
import com.doggy.clip_manager.feature.editor.engine.TextOverlay
import com.doggy.clip_manager.feature.editor.engine.UnsupportedStreamCopyException
import java.io.File

@UnstableApi
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorToolPanel(
    viewModel: EditorViewModel,
    overlays: List<OverlaySpec>,
    modifier: Modifier = Modifier,
    onOpen: (path: String) -> Unit = {},
) {
    val padding = dimensionResource(R.dimen.feature_editor_overlay_padding_horizontal)
    val contentColor = colorResource(R.color.feature_editor_content)

    val outcome = rememberCutOutcome(viewModel)
    val selection = viewModel.selection
    Column(modifier.background(colorResource(R.color.feature_editor_scrim))) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(padding),
            verticalArrangement = Arrangement.spacedBy(padding),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = viewModel::end) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.feature_editor_close), tint = contentColor)
                }
                Text(
                    viewModel.path?.let { File(it).name }.orEmpty(),
                    color = contentColor,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    stringResource(
                        R.string.feature_editor_selection,
                        formatTime(selection.startUs / US_PER_MS),
                        formatTime(selection.endUs / US_PER_MS),
                    ),
                    color = contentColor,
                    style = MaterialTheme.typography.bodySmall,
                )
                IconButton(onClick = { viewModel.toggleFullscreen() }) {
                    Icon(
                        imageVector = if (viewModel.fullscreen) ClipIcons.FullscreenExit else ClipIcons.Fullscreen,
                        contentDescription = stringResource(
                            if (viewModel.fullscreen) R.string.feature_editor_exit_fullscreen else R.string.feature_editor_fullscreen,
                        ),
                        tint = contentColor,
                    )
                }
            }
            TrimBar(
                path = viewModel.path,
                range = selection,
                durationUs = viewModel.durationUs,
                onRangeChange = { start, end -> viewModel.setSelection(start, end) },
            )

            val defaultText = stringResource(R.string.feature_editor_text_default)
            CutModeSection(
                selected = viewModel.cutMode,
                spacing = padding,
                onSelect = viewModel::chooseCutMode,
                onAddText = { viewModel.addTextOverlay(defaultText) },
            )

            Row(horizontalArrangement = Arrangement.spacedBy(padding), verticalAlignment = Alignment.CenterVertically) {
                RatioPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = viewModel.ratioPreset == preset,
                        onClick = { viewModel.chooseRatio(preset) },
                        label = { Text(stringResource(ratioLabel(preset))) },
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(padding), verticalAlignment = Alignment.CenterVertically) {
                FrameMode.entries.forEach { mode ->
                    FilterChip(
                        selected = viewModel.frameMode == mode,
                        onClick = { viewModel.chooseFrameMode(mode) },
                        enabled = viewModel.ratioPreset != RatioPreset.ORIGINAL,
                        label = { Text(stringResource(frameModeLabel(mode))) },
                    )
                }
            }

            SpeedSection(viewModel, contentColor, padding)
            FlipSection(viewModel, contentColor, padding)

            overlays.forEach { overlay ->
                OverlayRow(
                    overlay = overlay,
                    selected = overlay.id == viewModel.selectedOverlayId,
                    contentColor = contentColor,
                    onSelect = { viewModel.select(if (overlay.id == viewModel.selectedOverlayId) null else overlay.id) },
                    onRemove = { viewModel.remove(overlay.id) },
                )
                val selectedText = overlay as? TextOverlay
                if (selectedText != null && overlay.id == viewModel.selectedOverlayId) {
                    TextOverlayControls(selectedText, contentColor) { viewModel.update(it) }
                }
            }
        }

        ExportFooter(viewModel, outcome, contentColor, onOpen, Modifier.padding(start = padding, end = padding, bottom = padding))
    }
}

@UnstableApi
@Composable
private fun ExportFooter(viewModel: EditorViewModel, outcome: CutOutcome, contentColor: Color, onOpen: (path: String) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val spacing = dimensionResource(R.dimen.feature_editor_overlay_padding_horizontal)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(spacing)) {
        val state = viewModel.exportState
        if (state is EditState.Running) {
            LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
            if (state.slowState != SlowState.NORMAL) {
                Text(
                    stringResource(
                        if (state.slowState == SlowState.STALLED) R.string.feature_editor_stalled
                        else R.string.feature_editor_slow,
                    ),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        val status = exportStatus(state)
        if (status != null) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                status,
                color = contentColor,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            when (state) {
                is EditState.Running -> TextButton(onClick = viewModel::stopExport) { Text(stringResource(R.string.feature_editor_stop)) }
                is EditState.Completed -> TextButton(onClick = { onOpen(state.outputPath) }) { Text(stringResource(R.string.feature_editor_open)) }
                else -> Unit
            }
        }
        val note = outcomeNote(outcome)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing)) {
            if (note != null) {
                Text(
                    note,
                    color = if (outcome.refused) MaterialTheme.colorScheme.error else contentColor,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
            }
            Button(
                onClick = { viewModel.exportSpec()?.let { EditService.start(context, it) } },
                enabled = viewModel.path != null && !isExporting(state) && !outcome.refused,
                modifier = if (note == null) Modifier.fillMaxWidth() else Modifier,
            ) {
                Text(stringResource(R.string.feature_editor_export))
            }
        }
    }
}

@UnstableApi
@Composable
private fun rememberCutOutcome(viewModel: EditorViewModel): CutOutcome {
    val check = LocalStreamCopyCheck.current
    val path = viewModel.path
    val verdict by produceState<SourceVerdict?>(null, check, path) {
        value = null
        value = path?.let { check.check(it) }
    }
    val spec = viewModel.exportSpec() ?: return CutOutcome.Checking
    return cutOutcome(spec.cutMode, EditPlanner.effectiveCutMode(spec.cutMode, spec.effects), verdict)
}

@Composable
private fun exportStatus(state: EditState): String? = when (state) {
    EditState.Idle -> null
    is EditState.Running -> stringResource(R.string.feature_editor_running, (state.progress * 100).toInt())
    is EditState.Completed -> {
        val output = File(state.outputPath)
        stringResource(R.string.feature_editor_completed, output.parentFile?.name.orEmpty(), output.name)
    }
    is EditState.Failed -> when (val error = state.error) {
        is UnsupportedStreamCopyException -> losslessBlockedText(error.block)
        else -> stringResource(R.string.feature_editor_failed, error::class.java.simpleName)
    }
    EditState.Cancelled -> stringResource(R.string.feature_editor_cancelled)
}

private fun ratioLabel(preset: RatioPreset): Int = when (preset) {
    RatioPreset.ORIGINAL -> R.string.feature_editor_ratio_original
    RatioPreset.SQUARE -> R.string.feature_editor_ratio_square
    RatioPreset.WIDE -> R.string.feature_editor_ratio_wide
    RatioPreset.TALL -> R.string.feature_editor_ratio_tall
    RatioPreset.CLASSIC -> R.string.feature_editor_ratio_classic
}

private fun frameModeLabel(mode: FrameMode): Int = when (mode) {
    FrameMode.CROP -> R.string.feature_editor_mode_crop
    FrameMode.FIT -> R.string.feature_editor_mode_fit
    FrameMode.STRETCH -> R.string.feature_editor_mode_stretch
}
