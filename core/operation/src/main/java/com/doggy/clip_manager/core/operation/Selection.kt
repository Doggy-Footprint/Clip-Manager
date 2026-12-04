package com.doggy.clip_manager.core.operation

import com.doggy.clip_manager.core.model.FileOperationSource

internal class Selection(sources: Collection<FileOperationSource> = emptyList()) : AbstractList<FileOperationSource>() {
    private val members = LinkedHashSet(sources)
    private val order = members.toList()

    override val size: Int get() = order.size

    override fun get(index: Int): FileOperationSource = order[index]

    override fun contains(element: FileOperationSource): Boolean = element in members

    operator fun plus(source: FileOperationSource): Selection = if (source in members) this else Selection(order + source)

    operator fun minus(source: FileOperationSource): Selection = if (source in members) Selection(order - source) else this
}
