package com.doggy.clip_manager.feature.documentviewer.pdf

import androidx.compose.runtime.mutableStateMapOf

internal class PageCache<V : Any>(private val budgetBytes: Long, private val sizeOf: (V) -> Long) {
    private val entries = mutableStateMapOf<Int, V>()
    private val recency = LinkedHashSet<Int>()
    private val pinned = HashSet<Int>()

    var totalBytes = 0L
        private set

    operator fun get(page: Int): V? = entries[page]

    fun put(page: Int, value: V) {
        entries.put(page, value)?.let { totalBytes -= sizeOf(it) }
        totalBytes += sizeOf(value)
        touch(page)
        trim()
    }

    fun pin(page: Int) {
        pinned += page
        touch(page)
    }

    fun unpin(page: Int) {
        pinned -= page
        trim()
    }

    private fun touch(page: Int) {
        recency.remove(page)
        recency.add(page)
    }

    private fun trim() {
        val oldestFirst = recency.iterator()
        while (totalBytes > budgetBytes && oldestFirst.hasNext()) {
            val page = oldestFirst.next()
            if (page !in pinned) {
                oldestFirst.remove()
                entries.remove(page)?.let { totalBytes -= sizeOf(it) }
            }
        }
    }
}
