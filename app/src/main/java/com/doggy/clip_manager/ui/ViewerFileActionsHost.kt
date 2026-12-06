package com.doggy.clip_manager.ui

import android.content.ContentResolver
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.handoff.FileHandoff
import com.doggy.clip_manager.core.handoff.rememberFileHandoff
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.ui.LocalViewerFileActions
import com.doggy.clip_manager.core.ui.ViewerFileActions
import java.io.File
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ViewerFileActionsHost(
    request: OpenRequest?,
    navigator: ShellNavigator,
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
                onDelete = { withSource { if (operations.deletedFromViewer(it)) navigator.closeDeleted(open) } },
            )
        }
    }
    CompositionLocalProvider(LocalViewerFileActions provides actions, content = content)
}

private suspend fun OperationViewModel.deletedFromViewer(source: FileOperationSource): Boolean = coroutineScope {
    val trashed = async(start = CoroutineStart.UNDISPATCHED) { trashed.first { it == source } }
    deleteOfferingShellUndo(listOf(source)).also { started -> if (started) trashed.await() else trashed.cancel() }
}

private suspend fun OpenRequest.source(resolver: ContentResolver): FileOperationSource = when (this) {
    is OpenRequest.Video -> FileOperationSource.Local(File(path))
    is OpenRequest.File -> source
    is OpenRequest.Image -> withContext(Dispatchers.IO) { resolver.photoSource(Uri.parse(uri)) }
}

private fun ContentResolver.photoSource(uri: Uri): FileOperationSource =
    column(uri, MediaStore.MediaColumns.DATA)?.let(::File)?.takeIf { it.isFile }?.let { FileOperationSource.Local(it) }
        ?: FileOperationSource.Content(uri.toString(), column(uri, OpenableColumns.DISPLAY_NAME) ?: uri.lastPathSegment.orEmpty())

private fun ContentResolver.column(uri: Uri, name: String): String? =
    query(uri, arrayOf(name), null, null, null)?.use { cursor ->
        val index = cursor.getColumnIndex(name)
        if (index >= 0 && cursor.moveToFirst() && !cursor.isNull(index)) cursor.getString(index) else null
    }

private fun ShellNavigator.closeDeleted(request: OpenRequest) {
    val slot = when (request) {
        is OpenRequest.Video -> openState.videoSlot
        is OpenRequest.Overlay -> openState.overlaySlot
    }?.takeIf { it.request == request } ?: return
    val neighbor = slot.adjacent(1) ?: slot.adjacent(-1)
    when {
        neighbor != null -> open(neighbor, slot.queue - request)
        request is OpenRequest.Video -> closeVideo()
        request is OpenRequest.Overlay -> closeOverlay()
    }
}
