package com.doggy.clip_manager.core.operation

import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File

private fun FileOperationSource.asPath(): File? = when (this) {
    is FileOperationSource.Local -> file
    is FileOperationSource.Archived -> File(archive, path)
    is FileOperationSource.Content -> null
}

internal fun List<FileOperationSource>.withoutContentsOfOthers(): List<FileOperationSource> {
    val paths = mapNotNullTo(HashSet()) { it.asPath() }
    return filterNot { source -> generateSequence(source.asPath()?.parentFile) { it.parentFile }.any { it in paths } }
}

internal class Selection(sources: Collection<FileOperationSource> = emptyList()) : AbstractList<FileOperationSource>() {
    private val members = LinkedHashSet(sources)
    private val order = members.toList()

    override val size: Int get() = order.size

    override fun get(index: Int): FileOperationSource = order[index]

    override fun contains(element: FileOperationSource): Boolean = element in members

    operator fun plus(source: FileOperationSource): Selection = if (source in members) this else Selection(order + source)

    operator fun minus(source: FileOperationSource): Selection = if (source in members) Selection(order - source) else this

    fun without(sources: Collection<FileOperationSource>): Selection {
        val gone = sources.toHashSet()
        return if (order.none { it in gone }) this else Selection(order.filterNot { it in gone })
    }
}
