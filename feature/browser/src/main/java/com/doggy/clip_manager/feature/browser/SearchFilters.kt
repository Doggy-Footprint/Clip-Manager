package com.doggy.clip_manager.feature.browser

import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.ViewerKind
import java.util.Calendar
import java.util.concurrent.TimeUnit

enum class EntryType { FOLDER, VIDEO, IMAGE, AUDIO, COMIC, DOCUMENT, ARCHIVE }

enum class ModifiedWithin(private val days: Long) {
    TODAY(0),
    WEEK(7),
    MONTH(30),
    YEAR(365),
    ;

    internal fun start(now: Long): Long = if (this == TODAY) startOfDay(now) else now - TimeUnit.DAYS.toMillis(days)
}

enum class MinSize(internal val bytes: Long) {
    MB_10(10L shl 20),
    MB_100(100L shl 20),
    GB_1(1L shl 30),
}

data class SearchFilters(
    val types: Set<EntryType> = emptySet(),
    val modified: ModifiedWithin? = null,
    val minSize: MinSize? = null,
) {
    val active: Boolean get() = types.isNotEmpty() || modified != null || minSize != null

    internal fun accepting(now: Long): (FileEntry) -> Boolean {
        val modifiedFrom = modified?.start(now)
        return { entry ->
            (types.isEmpty() || typeOf(entry) in types) &&
                (modifiedFrom == null || !entry.isDirectory && (entry.modifiedMillis ?: Long.MIN_VALUE) >= modifiedFrom) &&
                (minSize == null || !entry.isDirectory && entry.sizeBytes >= minSize.bytes)
        }
    }
}

private val officeExtensions =
    setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "hwp", "hwpx", "odt", "ods", "odp", "rtf", "epub")

internal fun typeOf(entry: FileEntry): EntryType? {
    if (entry.isDirectory) return EntryType.FOLDER
    if (entry.isVideo) return EntryType.VIDEO
    val name = entry.file.name
    return when (ViewerKind.of(name)) {
        ViewerKind.VIDEO -> EntryType.VIDEO
        ViewerKind.IMAGE -> EntryType.IMAGE
        ViewerKind.AUDIO -> EntryType.AUDIO
        ViewerKind.CBZ -> EntryType.COMIC
        ViewerKind.PDF, ViewerKind.TEXT -> EntryType.DOCUMENT
        ViewerKind.UNSUPPORTED -> when {
            isArchiveName(name) -> EntryType.ARCHIVE
            entry.file.extension.lowercase() in officeExtensions -> EntryType.DOCUMENT
            else -> null
        }
    }
}

private fun startOfDay(now: Long): Long = Calendar.getInstance().apply {
    timeInMillis = now
    listOf(Calendar.HOUR_OF_DAY, Calendar.MINUTE, Calendar.SECOND, Calendar.MILLISECOND).forEach { set(it, 0) }
}.timeInMillis
