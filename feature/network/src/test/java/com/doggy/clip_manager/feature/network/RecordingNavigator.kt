package com.doggy.clip_manager.feature.network

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenSlot
import com.doggy.clip_manager.core.extension.OpenState
import com.doggy.clip_manager.core.model.FileOperationSource

internal class RecordingNavigator : ExtensionNavigator {
    override val openState = OpenState()
    override val isFullscreen = false
    val opened = mutableListOf<OpenSlot<OpenRequest>>()

    override fun open(request: OpenRequest, queue: List<OpenRequest>) {
        opened += OpenSlot(request, queue)
    }

    override fun adjacent(from: OpenRequest, offset: Int): OpenRequest? = null

    override fun openAdjacent(from: OpenRequest, offset: Int) = Unit

    override fun closeOverlay() = Unit

    override fun closeVideo() = Unit

    override fun setFullscreen(fullscreen: Boolean) = Unit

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
