package com.doggy.clip_manager.core.extension

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import java.io.File

private const val SAVED_QUEUE_REACH = 50

private const val RECORD_FIELDS = 4

private enum class SavedRequest { VIDEO, IMAGE, LOCAL, CONTENT, ARCHIVED }

private fun fields(type: SavedRequest, first: String, second: String = ""): List<String> = listOf(type.name, first, second)

private fun OpenRequest.record(): List<String>? = when (this) {
    is OpenRequest.Video -> fields(SavedRequest.VIDEO, path)
    is OpenRequest.Image -> fields(SavedRequest.IMAGE, uri)
    is OpenRequest.File -> when (val source = source) {
        is FileOperationSource.Local -> fields(SavedRequest.LOCAL, source.file.path)
        is FileOperationSource.Content -> fields(SavedRequest.CONTENT, source.uri, source.name)
        is FileOperationSource.Archived -> fields(SavedRequest.ARCHIVED, source.archive.path, source.path).takeIf { source.password == null }
    }.takeIf { password == null }
}?.plus(kind.name)

private fun requestOf(record: List<String>): OpenRequest {
    val (type, first, second, kind) = record
    val viewer = ViewerKind.valueOf(kind)
    return when (SavedRequest.valueOf(type)) {
        SavedRequest.VIDEO -> OpenRequest.Video(first)
        SavedRequest.IMAGE -> OpenRequest.Image(first)
        SavedRequest.LOCAL -> OpenRequest.File(FileOperationSource.Local(File(first)), viewer)
        SavedRequest.CONTENT -> OpenRequest.File(FileOperationSource.Content(first, second), viewer)
        SavedRequest.ARCHIVED -> OpenRequest.File(FileOperationSource.Archived(File(first), second), viewer)
    }
}

private fun OpenSlot<*>.records(): ArrayList<String>? {
    val shown = request.record() ?: return null
    return ArrayList(shown + nearby(SAVED_QUEUE_REACH).flatMap { it.record().orEmpty() })
}

private inline fun <reified R : OpenRequest> slotOf(records: List<String>): OpenSlot<R>? {
    val requests = records.chunked(RECORD_FIELDS).map(::requestOf)
    val shown = requests.first() as? R ?: return null
    return OpenSlot(shown, requests.drop(1))
}

internal val openStateSaver: Saver<OpenState, Any> = listSaver<OpenState, ArrayList<String>?>(
    save = { state -> listOf(state.videoSlot?.records(), state.overlaySlot?.records()) },
    restore = { saved -> OpenState(videoSlot = saved[0]?.let { slotOf(it) }, overlaySlot = saved[1]?.let { slotOf(it) }) },
)

val BrowsingSaver: Saver<FileOperationSource?, Any> = listSaver<FileOperationSource?, String>(
    save = { archive -> archive?.let { OpenRequest.File(it).record() }.orEmpty() },
    restore = { record -> (requestOf(record) as? OpenRequest.File)?.source },
)
