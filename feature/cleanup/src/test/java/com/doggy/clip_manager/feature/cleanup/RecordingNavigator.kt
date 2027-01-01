package com.doggy.clip_manager.feature.cleanup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenSlot
import com.doggy.clip_manager.core.extension.OpenState
import com.doggy.clip_manager.core.model.FileOperationSource

internal class RecordingNavigator(initial: OpenState = OpenState()) : ExtensionNavigator {
    override var openState by mutableStateOf(initial)
    private val fullscreenShown = mutableStateOf(false)
    override val isFullscreen: Boolean get() = fullscreenShown.value
    val opened = mutableListOf<OpenSlot<OpenRequest>>()

    override fun open(request: OpenRequest, queue: List<OpenRequest>) {
        opened += OpenSlot(request, queue)
        openState = openState.open(request, queue)
    }

    override fun adjacent(from: OpenRequest, offset: Int): OpenRequest? = openState.adjacent(from, offset)

    override fun openAdjacent(from: OpenRequest, offset: Int) {
        openState = openState.openAdjacent(from, offset)
    }

    override fun closeOverlay() {
        openState = openState.closeOverlay()
    }

    override fun closeVideo() {
        openState = openState.closeVideo()
    }

    override fun setFullscreen(fullscreen: Boolean) {
        fullscreenShown.value = fullscreen
    }

    override fun openSettings(sectionId: String?) = Unit

    override var browsing by mutableStateOf<FileOperationSource?>(null)
        private set

    override fun browse(archive: FileOperationSource) {
        browsing = archive
    }

    override fun consumeBrowse() {
        browsing = null
    }
}
