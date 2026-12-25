package com.doggy.clip_manager.feature.media_grid

import android.content.res.Resources
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMerge
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.extension.SelectionAction
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
internal class MergeViewModel @Inject constructor(private val files: MergeFiles) : ViewModel() {
    fun merge(sources: List<FileOperationSource>, onResult: (MergeResult) -> Unit) {
        viewModelScope.launch { onResult(files.merge(sources)) }
    }

    fun dissolve(sources: List<FileOperationSource>, onDone: () -> Unit) {
        viewModelScope.launch {
            files.dissolve(sources)
            onDone()
        }
    }
}

internal class MergeAction @Inject constructor(private val files: MergeFiles) : SelectionAction {
    override val id = "media-grid.merge"
    override val icon = Icons.AutoMirrored.Rounded.CallMerge
    override val order = 100

    @Composable
    override fun label() = stringResource(R.string.feature_media_grid_merge)

    override suspend fun appliesTo(sources: List<FileOperationSource>) = files.canMerge(sources)

    @Composable
    override fun rememberOnClick(): (List<FileOperationSource>) -> Unit {
        val merging: MergeViewModel = hiltViewModel()
        val operations: OperationViewModel = hiltViewModel()
        val resources = LocalContext.current.resources
        return { sources ->
            merging.merge(sources) { result ->
                if (result is MergeResult.Merged) operations.clearSelection()
                operations.filesChanged(resources.messageOf(result))
            }
        }
    }
}

internal class DissolveAction @Inject constructor(private val files: MergeFiles) : SelectionAction {
    override val id = "media-grid.dissolve"
    override val icon = Icons.AutoMirrored.Rounded.CallSplit
    override val order = 101

    @Composable
    override fun label() = stringResource(R.string.feature_media_grid_dissolve)

    override suspend fun appliesTo(sources: List<FileOperationSource>) = files.canDissolve(sources)

    @Composable
    override fun rememberOnClick(): (List<FileOperationSource>) -> Unit {
        val merging: MergeViewModel = hiltViewModel()
        val operations: OperationViewModel = hiltViewModel()
        val done = stringResource(R.string.feature_media_grid_dissolved)
        return { sources ->
            merging.dissolve(sources) {
                operations.clearSelection()
                operations.filesChanged(done)
            }
        }
    }
}

private fun Resources.messageOf(result: MergeResult): String = when (result) {
    is MergeResult.Merged -> getString(R.string.feature_media_grid_merged, result.files)
    MergeResult.Unreadable -> getString(R.string.feature_media_grid_merge_unreadable)
    MergeResult.SameContent -> getString(R.string.feature_media_grid_merge_same_content)
}
