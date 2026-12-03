package com.doggy.clip_manager.core.extension

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.staticCompositionLocalOf
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind

sealed interface OpenRequest {
    val kind: ViewerKind

    data class Video(val path: String) : OpenRequest {
        override val kind: ViewerKind get() = ViewerKind.VIDEO
    }

    sealed interface Overlay : OpenRequest

    data class Image(val uri: String) : Overlay {
        override val kind: ViewerKind get() = ViewerKind.IMAGE
    }

    data class File(val source: FileOperationSource) : Overlay {
        override val kind: ViewerKind get() = ViewerKind.of(source.name)
    }
}

data class OpenSlot<out R : OpenRequest>(val request: R, val queue: List<OpenRequest> = emptyList()) {
    private val sameKind = queue.filter { it.kind == request.kind }
    private val position = sameKind.indexOf(request)

    fun adjacent(offset: Int): OpenRequest? = if (position < 0) null else sameKind.getOrNull(position + offset)
}

data class OpenState(
    val videoSlot: OpenSlot<OpenRequest.Video>? = null,
    val overlaySlot: OpenSlot<OpenRequest.Overlay>? = null,
) {
    val video: String? get() = videoSlot?.request?.path
    val overlay: OpenRequest.Overlay? get() = overlaySlot?.request
    val current: OpenRequest? get() = overlay ?: videoSlot?.request

    fun open(request: OpenRequest, queue: List<OpenRequest> = emptyList()): OpenState = when (request) {
        is OpenRequest.Video -> OpenState(videoSlot = OpenSlot(request, queue))
        is OpenRequest.Overlay -> copy(overlaySlot = OpenSlot(request, queue))
    }

    fun adjacent(from: OpenRequest, offset: Int): OpenRequest? = slotShowing(from)?.adjacent(offset)

    fun openAdjacent(from: OpenRequest, offset: Int): OpenState {
        val slot = slotShowing(from) ?: return this
        return slot.adjacent(offset)?.let { open(it, slot.queue) } ?: this
    }

    fun closeOverlay(): OpenState = copy(overlaySlot = null)

    private fun slotShowing(request: OpenRequest): OpenSlot<OpenRequest>? = when (request) {
        is OpenRequest.Video -> videoSlot
        is OpenRequest.Overlay -> overlaySlot
    }?.takeIf { it.request == request }

    companion object {
        val Saver: Saver<OpenState, Any> = listSaver(
            save = { listOf(it.video, (it.overlay as? OpenRequest.Image)?.uri) },
            restore = { saved ->
                OpenState(
                    videoSlot = saved[0]?.let { OpenSlot(OpenRequest.Video(it)) },
                    overlaySlot = saved[1]?.let { OpenSlot(OpenRequest.Image(it)) },
                )
            },
        )
    }
}

interface ExtensionNavigator {
    val openState: OpenState

    val isFullscreen: Boolean

    fun open(request: OpenRequest, queue: List<OpenRequest> = emptyList())

    fun adjacent(from: OpenRequest, offset: Int): OpenRequest?

    fun openAdjacent(from: OpenRequest, offset: Int)

    fun closeOverlay()

    fun setFullscreen(fullscreen: Boolean)

    fun openSettings(sectionId: String? = null)
}

val LocalExtensionNavigator = staticCompositionLocalOf<ExtensionNavigator> {
    error("LocalExtensionNavigator is provided only inside ClipApp")
}

val LocalCompactSideLayer = compositionLocalOf { false }
