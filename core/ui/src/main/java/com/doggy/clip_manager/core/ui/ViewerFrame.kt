package com.doggy.clip_manager.core.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.doggy.clip_manager.core.data.operation.userMessageOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface ViewerState<out T> {
    data object Loading : ViewerState<Nothing>

    data class Failed(val message: String) : ViewerState<Nothing>

    data class Ready<out T>(val value: T) : ViewerState<T>
}

suspend fun <T> loadViewerState(load: suspend () -> T): ViewerState<T> = withContext(Dispatchers.IO) {
    try {
        ViewerState.Ready(load())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        ViewerState.Failed(viewerMessageOf(e))
    }
}

private fun viewerMessageOf(error: Throwable): String =
    (error as? IllegalStateException)?.message ?: userMessageOf(error, fallback = "파일을 열 수 없습니다")

@Composable
fun <T> rememberViewerState(key: Any, load: suspend () -> T): ViewerState<T> {
    var state by remember(key) { mutableStateOf<ViewerState<T>>(ViewerState.Loading) }
    LaunchedEffect(key) { state = loadViewerState(load) }
    return state
}

@Composable
fun <T> ViewerFrame(
    state: ViewerState<T>,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "",
    immersive: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (T) -> Unit,
) {
    BackHandler(onBack = onClose)
    val fileActions = LocalViewerFileActions.current
    if (immersive && state is ViewerState.Ready) {
        Box(modifier.fillMaxSize()) { content(state.value) }
    } else {
        Column(modifier.fillMaxSize()) {
            ViewerCloseBar(title = title, onClose = onClose, modifier = Modifier.fillMaxWidth()) {
                actions()
                if (fileActions != null) ViewerFileMenu(fileActions)
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (state) {
                    ViewerState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    is ViewerState.Failed -> Text(state.message, modifier = Modifier.align(Alignment.Center))
                    is ViewerState.Ready -> content(state.value)
                }
            }
        }
    }
}
