package com.doggy.clip_manager.core.extension

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.staticCompositionLocalOf
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind

/** Something a feature asks the main layer to show, through [ExtensionNavigator.open]. */
sealed interface OpenRequest {
    /** Picks the one [ViewerProvider] that shows this request. */
    val kind: ViewerKind

    /** A local video file, played by path. */
    data class Video(val path: String) : OpenRequest {
        override val kind: ViewerKind get() = ViewerKind.VIDEO
    }

    /** Shown in place of the video, which stays loaded and comes back when this closes. */
    sealed interface Overlay : OpenRequest

    /** An image, shown by its URI. */
    data class Image(val uri: String) : Overlay {
        override val kind: ViewerKind get() = ViewerKind.IMAGE
    }

    /** A file the viewer opens by kind: audio, a video without a path, PDF, text, a comic archive or an archive entry. */
    data class File(val source: FileOperationSource) : Overlay {
        override val kind: ViewerKind get() = ViewerKind.of(source.name)
    }
}

/** What the main layer shows: the loaded video, and the image or file shown in its place. */
data class OpenState(val video: String? = null, val overlay: OpenRequest.Overlay? = null) {
    /** The request the main layer renders now, or `null` before anything was opened. */
    val current: OpenRequest? get() = overlay ?: video?.let(OpenRequest::Video)

    fun open(request: OpenRequest): OpenState = when (request) {
        is OpenRequest.Video -> OpenState(video = request.path)
        is OpenRequest.Overlay -> copy(overlay = request)
    }

    fun closeOverlay(): OpenState = copy(overlay = null)

    companion object {
        /** Keeps the video and an open image. A file source cannot be saved, so an open file closes. */
        val Saver: Saver<OpenState, Any> = listSaver(
            save = { listOf(it.video, (it.overlay as? OpenRequest.Image)?.uri) },
            restore = { OpenState(video = it[0], overlay = it[1]?.let(OpenRequest::Image)) },
        )
    }
}

/** The shell's navigation, given to every contribution through [LocalExtensionNavigator]. */
interface ExtensionNavigator {
    /** What the main layer shows. Reading it in composition follows its changes. */
    val openState: OpenState

    /** Whether the main layer fills the window, hiding the rail and the side layer. */
    val isFullscreen: Boolean

    fun open(request: OpenRequest)

    /** Closes the image or file shown in place of the video. */
    fun closeOverlay()

    fun setFullscreen(fullscreen: Boolean)

    fun openSettings(sectionId: String? = null)
}

val LocalExtensionNavigator = staticCompositionLocalOf<ExtensionNavigator> {
    error("LocalExtensionNavigator is provided only inside ClipApp")
}

/** True while the side layer is the narrow strip of the thin layout, where side content shows icons only. */
val LocalCompactSideLayer = compositionLocalOf { false }
