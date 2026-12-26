package com.doggy.clip_manager.feature.videoplayer.export

import java.io.File

private const val LONGEST_NAME_BYTES = 255

private fun bytesOf(text: String): Int = text.toByteArray(Charsets.UTF_8).size

private fun nameOf(stem: String, ending: String): String {
    var kept = stem
    while (bytesOf(kept) + bytesOf(ending) > LONGEST_NAME_BYTES) kept = kept.substring(0, kept.offsetByCodePoints(kept.length, -1))
    return kept + ending
}

internal class ExportNames(private val format: ExportFormat, sounds: List<File>) {
    private val namedInFull = sounds.groupBy { it.nameWithoutExtension.lowercase() }.values
        .filter { it.size > 1 }.flatten().mapTo(HashSet()) { it.name }
    private val fullNamesInUse = namedInFull.mapTo(HashSet()) { fullNameOf(File(it)).lowercase() }

    init {
        do {
            val displaced = sounds.filter { it.name !in namedInFull && shortNameOf(it).lowercase() in fullNamesInUse }
            namedInFull += displaced.map { it.name }
            fullNamesInUse += displaced.map { fullNameOf(it).lowercase() }
        } while (displaced.isNotEmpty())
    }

    private val shortNames = sounds.filterNot { it.name in namedInFull }.mapTo(HashSet()) { shortNameOf(it).lowercase() }

    fun of(source: File): String {
        val short = shortNameOf(source)
        return if (source.name in namedInFull || short.lowercase() in fullNamesInUse) fullNameOf(source) else short
    }

    fun savedNamesOf(source: File): Set<String> =
        setOfNotNull(of(source).lowercase(), fullNameOf(source).lowercase().takeIf { it !in shortNames })

    private fun shortNameOf(source: File) = nameOf(source.nameWithoutExtension, ".${format.extension}")

    private fun fullNameOf(source: File) = nameOf(source.nameWithoutExtension, ".${source.extension}.${format.extension}")
}
