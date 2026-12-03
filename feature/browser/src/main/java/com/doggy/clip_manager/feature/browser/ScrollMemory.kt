package com.doggy.clip_manager.feature.browser

import com.doggy.clip_manager.core.data.ListingOptions
import java.io.File

internal data class ListPosition(val index: Int = 0, val offset: Int = 0)

private data class KeptPosition(val options: ListingOptions, val position: ListPosition)

internal class ScrollMemory {
    private val positions = mutableMapOf<File, KeptPosition>()

    fun startOf(location: File, options: ListingOptions): ListPosition =
        positions[location]?.takeIf { it.options == options }?.position ?: ListPosition()

    fun keep(location: File, options: ListingOptions, position: ListPosition) {
        positions[location] = KeptPosition(options, position)
    }

    fun enter(from: File, to: File) {
        positions.keys.retainAll { from.startsWith(it) && to.startsWith(it) && it != to }
    }
}
