package com.doggy.clip_manager.core.data.operation

import java.io.File

private const val ZIP_SUFFIX = ".zip"
private const val FALLBACK_ZIP_NAME = "archive$ZIP_SUFFIX"

fun zipBaseOf(name: String, isDirectory: Boolean): String = when {
    isDirectory -> name
    ArchiveFormats.detect(name) != null -> ArchiveFormats.stem(name)
    else -> name.substringBeforeLast('.').ifEmpty { name }
}

fun suggestZipName(base: String, dir: File): String {
    val wanted = "${base.trim()}$ZIP_SUFFIX".takeIf { base.isNotBlank() && parseEntryName(it) is ParsedName.Valid }
    return nextFreeName(wanted ?: FALLBACK_ZIP_NAME, caseInsensitiveNames(dir.list().orEmpty().asList()))
}

fun zipStemLength(name: String): Int =
    if (name.endsWith(ZIP_SUFFIX, ignoreCase = true)) name.length - ZIP_SUFFIX.length else name.length

internal fun zipFileName(raw: String): String {
    val name = raw.trim()
    val stem = name.take(zipStemLength(name))
    return when {
        stem.isBlank() -> ""
        stem.length < name.length -> name
        else -> name + ZIP_SUFFIX
    }
}
