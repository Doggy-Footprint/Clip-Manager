package com.doggy.clip_manager.feature.videoplayer

import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenSlot

internal data class PlayQueue(private val navigator: ExtensionNavigator, val request: OpenRequest, val requests: List<OpenRequest>) {
    fun open(next: OpenRequest, among: List<OpenRequest>): PlayQueue? {
        if (navigator.slotShowing(request) == null) return null
        navigator.open(next, among)
        return PlayQueue(navigator, next, among)
    }
}

internal fun playQueue(navigator: ExtensionNavigator, request: OpenRequest): PlayQueue {
    val sameKind = navigator.slotShowing(request)?.queue.orEmpty().filter { it.kind == request.kind }
    return PlayQueue(navigator, request, if (request in sameKind) sameKind else listOf(request))
}

private fun ExtensionNavigator.slotShowing(request: OpenRequest): OpenSlot<OpenRequest>? = when (request) {
    is OpenRequest.Video -> openState.videoSlot
    is OpenRequest.Overlay -> openState.overlaySlot
}?.takeIf { it.request == request }
