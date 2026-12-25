package com.doggy.clip_manager.feature.fileinfo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun FavoritingFlow(viewModel: FavoritingViewModel, onMessage: (String) -> Unit) {
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val result by viewModel.result.collectAsStateWithLifecycle()
    progress?.let { ReadingDialog(it, viewModel::cancel) }
    result?.let { done ->
        val message = done.message()
        LaunchedEffect(done) {
            onMessage(message)
            viewModel.consumeResult()
        }
    }
}

@Composable
private fun FavoritingResult.message(): String {
    if (changed == 0) return stringResource(R.string.feature_file_info_result_favorite_none)
    val done = if (favorite) R.string.feature_file_info_result_favorite_added else R.string.feature_file_info_result_favorite_removed
    val leftOver = if (leftOut > 0) stringResource(R.string.feature_file_info_result_favorite_left_out, leftOut) else null
    return listOfNotNull(stringResource(done, changed), leftOver).joinToString(". ")
}
