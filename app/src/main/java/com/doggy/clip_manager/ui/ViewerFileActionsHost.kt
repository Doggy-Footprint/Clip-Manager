package com.doggy.clip_manager.ui

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.handoff.FileHandoff
import com.doggy.clip_manager.core.handoff.rememberFileHandoff
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.ui.LocalViewerFileActions
import com.doggy.clip_manager.core.ui.ViewerFileActions
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ViewerFileActionsHost(
    request: OpenRequest?,
    navigator: ExtensionNavigator = LocalExtensionNavigator.current,
    operations: OperationViewModel = hiltViewModel(),
    handoff: FileHandoff = rememberFileHandoff(),
    content: @Composable () -> Unit,
) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    val actions = remember(request, navigator, operations, handoff, resolver) {
        request?.let { open ->
            fun withSource(act: suspend (FileOperationSource) -> Unit) = scope.launch { act(open.source(resolver)) }
            ViewerFileActions(
                onShare = { withSource { handoff.share(listOf(it)) } },
                onOpenWith = { withSource { handoff.openWith(it) } },
                onDelete = {
                    navigator.closeDeleted(open)
                    withSource { operations.delete(listOf(it), offerUndo = true) }
                },
            )
        }
    }
    CompositionLocalProvider(LocalViewerFileActions provides actions, content = content)
}

private suspend fun OpenRequest.source(resolver: ContentResolver): FileOperationSource = when (this) {
    is OpenRequest.Video -> FileOperationSource.Local(File(path))
    is OpenRequest.File -> source
    is OpenRequest.Image -> FileOperationSource.Content(uri, withContext(Dispatchers.IO) { resolver.displayName(Uri.parse(uri)) })
}

private fun ContentResolver.displayName(uri: Uri): String =
    query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        ?: uri.lastPathSegment.orEmpty()

private fun ExtensionNavigator.closeDeleted(request: OpenRequest) {
    val slot = when (request) {
        is OpenRequest.Video -> openState.videoSlot
        is OpenRequest.Overlay -> openState.overlaySlot
    }?.takeIf { it.request == request } ?: return
    val neighbor = slot.adjacent(1) ?: slot.adjacent(-1)
    when {
        neighbor != null -> open(neighbor, slot.queue - request)
        request is OpenRequest.Overlay -> closeOverlay()
    }
}
