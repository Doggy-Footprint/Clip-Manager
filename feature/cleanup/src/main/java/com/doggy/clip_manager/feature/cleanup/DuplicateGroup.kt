package com.doggy.clip_manager.feature.cleanup

internal class DuplicateGroup(val copies: List<FileCopy>) {
    init {
        require(copies.size > 1 && copies.areSeparateFiles()) { "one file is never its own duplicate" }
    }

    fun copiesStillOnDisk(): List<FileCopy> = copies.filter { it.isUnchanged(FileCopy.of(it.file)) }
}

private fun List<FileCopy>.areSeparateFiles(): Boolean =
    distinctBy { it.identity }.size == size && distinctBy { it.file.pathIgnoringCase }.size == size

internal class GroupChoice private constructor(val group: DuplicateGroup, val present: List<FileCopy>, private val marked: Set<FileCopy>) {
    constructor(group: DuplicateGroup) : this(group, group.copies, emptySet())

    val sizeBytes: Long get() = group.copies.first().sizeBytes
    val suggested: FileCopy? get() = present.firstOrNull()
    val doomed: List<FileCopy> get() = present.filter { it in marked }
    val isDuplicated: Boolean get() = present.size > 1
    private val keptCount: Int get() = present.count { it !in marked }

    fun isMarked(copy: FileCopy): Boolean = copy in marked

    fun isLastKept(copy: FileCopy): Boolean = copy !in marked && keptCount == 1

    fun toggle(copy: FileCopy): GroupChoice = when {
        copy !in present || isLastKept(copy) -> this
        copy in marked -> GroupChoice(group, present, marked - copy)
        else -> GroupChoice(group, present, marked + copy)
    }

    fun markAllButSuggested(): GroupChoice = GroupChoice(group, present, present.drop(1).toSet())

    fun unmarked(): GroupChoice = GroupChoice(group, present, emptySet())

    fun withPresent(copies: List<FileCopy>): GroupChoice {
        val stillMarked = marked.intersect(copies.toSet())
        return GroupChoice(group, copies, if (stillMarked.size < copies.size) stillMarked else emptySet())
    }

    fun isSafeToDelete(): Boolean {
        val now = present.mapNotNull { then -> FileCopy.of(then.file)?.takeIf(then::isUnchanged) }
        return keptCount > 0 && now.size == present.size && now.areSeparateFiles()
    }
}
