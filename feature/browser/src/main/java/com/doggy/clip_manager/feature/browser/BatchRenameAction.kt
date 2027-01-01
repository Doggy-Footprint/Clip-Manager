package com.doggy.clip_manager.feature.browser

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.extension.RootContent
import com.doggy.clip_manager.core.extension.SelectionAction
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import javax.inject.Inject

internal class BatchRenameAction @Inject constructor() : SelectionAction, RootContent {
    override val id = "feature_browser_batch_rename"
    override val icon = Icons.Rounded.DriveFileRenameOutline
    override val order = 10

    @Composable
    override fun label() = stringResource(R.string.feature_browser_rename)

    override suspend fun appliesTo(sources: List<FileOperationSource>) = sources.size > 1 && sources.all { it is FileOperationSource.Local }

    @Composable
    override fun rememberOnClick(): (List<FileOperationSource>) -> Unit {
        val renames: BatchRenameViewModel = hiltViewModel()
        return { sources -> renames.ask(sources.filterIsInstance<FileOperationSource.Local>().map { it.file }) }
    }

    @Composable
    override fun Content() = BatchRenameHost(hiltViewModel(), hiltViewModel())
}

@Composable
internal fun BatchRenameHost(renames: BatchRenameViewModel, operations: OperationViewModel) {
    LifecycleResumeEffect(renames) {
        renames.recover()
        onPauseOrDispose {}
    }
    val news = renames.news
    val message = when (news) {
        is RenameNews.Finished -> (news.result as? RenameResult.Renamed)?.let { stringResource(R.string.feature_browser_batch_done, it.count) }
        RenameNews.Recovered -> stringResource(R.string.feature_browser_batch_recovered)
        null -> null
    }
    LaunchedEffect(news) {
        if (news == null) return@LaunchedEffect
        if (news is RenameNews.Finished && news.result is RenameResult.Renamed) operations.clearSelection()
        operations.filesChanged(message)
        renames.consumeNews()
    }
    val progress by renames.progress.collectAsStateWithLifecycle()
    val busy by operations.busy.collectAsStateWithLifecycle()
    if (renames.sources.isNotEmpty()) {
        BatchRenameDialog(
            count = renames.sources.size,
            form = renames.form,
            preview = renames.preview,
            applicable = renames.applicable && !busy,
            progress = progress,
            undone = renames.undone,
            onEdit = renames::edit,
            onApply = renames::apply,
            onCancel = renames::cancel,
            onDismiss = renames::dismiss,
        )
    }
}
