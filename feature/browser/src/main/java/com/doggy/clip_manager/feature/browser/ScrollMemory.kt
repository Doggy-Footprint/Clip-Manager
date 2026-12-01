package com.doggy.clip_manager.feature.browser

import java.io.File

internal data class ListPosition(val index: Int = 0, val offset: Int = 0)

internal class ScrollMemory {
    private val positions = mutableMapOf<File, ListPosition>()

    fun startOf(location: File): ListPosition = positions[location] ?: ListPosition()

    fun keep(location: File, position: ListPosition) {
        positions[location] = position
    }

    fun enter(from: File, to: File) {
        positions.keys.retainAll { from.startsWith(it) && to.startsWith(it) && it != to }
    }
}
