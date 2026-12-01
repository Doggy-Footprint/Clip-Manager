package com.doggy.clip_manager.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface ViewerState<out T> {
    data object Loading : ViewerState<Nothing>

    data class Failed(val message: String) : ViewerState<Nothing>

    data class Ready<out T>(val value: T) : ViewerState<T>
}

suspend fun <T> loadViewerState(load: suspend () -> T): ViewerState<T> = withContext(Dispatchers.IO) {
    runCatching<ViewerState<T>> { ViewerState.Ready(load()) }
        .getOrElse { ViewerState.Failed(it.message ?: "열 수 없습니다") }
}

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
    closable: Boolean = true,
    content: @Composable (T) -> Unit,
) {
    Box(modifier.fillMaxSize()) {
        when (state) {
            ViewerState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            is ViewerState.Failed -> Text(state.message, modifier = Modifier.align(Alignment.Center))
            is ViewerState.Ready -> content(state.value)
        }
        if (closable) {
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopStart)) {
                Icon(ClipIcons.ArrowBack, contentDescription = "뒤로")
            }
        }
    }
}
