package com.doggy.clip_manager.feature.browser

import com.doggy.clip_manager.core.data.ListingOptions
import com.doggy.clip_manager.core.data.operation.OperationDestination
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.model.holding
import java.io.File

data class ArchiveLocation(
    val archive: File,
    val path: String,
    val password: CharArray?,
    val readOnly: Boolean,
    val source: FileOperationSource,
    val picturesOnly: Boolean,
) {
    val location: File get() = File(archive, path)
    val received: Boolean get() = source !is FileOperationSource.Local
}

data class OpeningArchive(val source: FileOperationSource, val path: String)

sealed interface BrowserUiState {
    data object Loading : BrowserUiState

    data class Success(
        val currentDir: File,
        val root: File,
        val entries: List<FileEntry>,
        val archive: ArchiveLocation? = null,
        val options: ListingOptions = ListingOptions(),
        val layout: EntryLayout = EntryLayout.LIST,
        val volumes: List<StorageVolume> = emptyList(),
    ) : BrowserUiState {
        val volume: StorageVolume? get() = volumes.holding(currentDir)
        val volumeRoot: File get() = volume?.root ?: root
        fun rootLabel(internalLabel: String): String = volume?.label ?: internalLabel
        val isAtRoot: Boolean get() = archive == null && currentDir.absolutePath == volumeRoot.absolutePath
        val location: File get() = archive?.location ?: currentDir
    }
}

internal fun BrowserUiState.Success.currentDestination(): OperationDestination =
    archive?.let { OperationDestination.ArchiveDirectory(it.archive, it.path) } ?: OperationDestination.Directory(currentDir)
