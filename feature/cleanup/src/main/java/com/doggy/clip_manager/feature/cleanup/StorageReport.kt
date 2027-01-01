package com.doggy.clip_manager.feature.cleanup

import com.doggy.clip_manager.core.model.StoredFile

internal const val LARGE_FILE_BYTES = 100_000_000L
internal const val LARGE_FILES_SHOWN = 500

internal class LargeFiles(val shown: List<StoredFile>, val total: Int)

internal data class StorageReport(val bytesByType: Map<StorageType, Long>, private val large: List<StoredFile>) {
    val totalBytes: Long get() = bytesByType.values.sum()

    fun largeFiles(only: StorageType?): LargeFiles {
        val matching = if (only == null) large else large.filter { StorageType.of(it.file.name) == only }
        return LargeFiles(matching.take(LARGE_FILES_SHOWN), matching.size)
    }

    companion object {
        fun of(largestFirst: List<StoredFile>) = StorageReport(
            bytesByType = StorageType.entries.associateWith { 0L } +
                largestFirst.groupingBy { StorageType.of(it.file.name) }.fold(0L) { sum, stored -> sum + stored.sizeBytes },
            large = largestFirst.takeWhile { it.sizeBytes >= LARGE_FILE_BYTES },
        )
    }
}

internal sealed interface ReportState {
    data object Loading : ReportState

    data object Failed : ReportState

    data class Ready(val report: StorageReport) : ReportState
}
