package com.doggy.clip_manager.feature.videoplayer

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import com.doggy.clip_manager.core.data.operation.NameChange
import com.doggy.clip_manager.core.extension.FileInfoEditor
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.operation.nameChangeMessage
import java.io.File

private val fileNameKeyboard = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false)

@Composable
internal fun RenameVideoDialog(
    file: File,
    viewModel: PlayerViewModel,
    onRename: suspend (File, String) -> NameChange,
    onDismiss: () -> Unit,
) {
    val name = file.name
    val stem = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
    NameDialog(
        title = stringResource(R.string.feature_video_player_rename),
        initial = TextFieldValue(name, TextRange(0, stem)),
        keyboard = fileNameKeyboard,
        hint = null,
        onSubmit = { input -> nameChangeMessage(viewModel.rename(file) { onRename(file, input) }, R.string.feature_video_player_rename_failed) },
        onDismiss = onDismiss,
    )
}

@Composable
internal fun VideoInfoDialog(file: File, editor: FileInfoEditor, onDismiss: () -> Unit) =
    editor.Content(file.path, MediaKind.VIDEO, onDismiss)

@Composable
internal fun MergeVideosDialog(viewModel: PlayerViewModel, mergeViewModel: MergeViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(mergeViewModel) {
        mergeViewModel.begin(viewModel.playback.timeline.files.map { File(it.path) }, viewModel.mergedGroup?.id)
    }
    MergeSheet(
        mergeViewModel,
        onResult = { result ->
            context.report(result)
            onDismiss()
        },
        onDismiss = onDismiss,
    )
}

private fun Context.report(result: MergeResult) {
    val message = when (result) {
        MergeResult.Failed -> getString(R.string.feature_video_player_merge_failed)
        is MergeResult.Done -> if (result.leftOut > 0) getString(R.string.feature_video_player_merge_left_out, result.leftOut) else return
    }
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
