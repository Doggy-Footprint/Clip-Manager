package com.doggy.clip_manager.feature.videoplayer

import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest

internal class PlayQueue(private val navigator: ExtensionNavigator, private val request: OpenRequest) {
    fun has(offset: Int): Boolean = navigator.adjacent(request, offset) != null

    fun move(offset: Int) = navigator.openAdjacent(request, offset)
}
