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

data class OpenState(val video: String? = null, val overlay: OpenRequest.Overlay? = null) {
    val current: OpenRequest? get() = overlay ?: video?.let(OpenRequest::Video)

    fun open(request: OpenRequest): OpenState = when (request) {
        is OpenRequest.Video -> OpenState(video = request.path)
        is OpenRequest.Overlay -> copy(overlay = request)
    }

    fun closeOverlay(): OpenState = copy(overlay = null)

    companion object {
        val Saver: Saver<OpenState, Any> = listSaver(
            save = { listOf(it.video, (it.overlay as? OpenRequest.Image)?.uri) },
            restore = { OpenState(video = it[0], overlay = it[1]?.let(OpenRequest::Image)) },
        )
    }
}

interface ExtensionNavigator {
    val openState: OpenState

    val isFullscreen: Boolean

    fun open(request: OpenRequest)

    fun closeOverlay()

    fun setFullscreen(fullscreen: Boolean)

    fun openSettings(sectionId: String? = null)
}

val LocalExtensionNavigator = staticCompositionLocalOf<ExtensionNavigator> {
    error("LocalExtensionNavigator is provided only inside ClipApp")
}

val LocalCompactSideLayer = compositionLocalOf { false }
