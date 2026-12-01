package com.doggy.clip_manager.feature.browser

import com.doggy.clip_manager.core.data.operation.zipBaseOf
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.FileOperationSource

internal fun BrowserUiState.Success.zipBase(sources: List<FileOperationSource>, shown: List<FileEntry>, internalLabel: String): String {
    val single = sources.singleOrNull() ?: return locationZipBase(internalLabel)
    val entry = shown.firstOrNull { operationSource(it, archive) == single }
    return zipBaseOf(single.name, isDirectory = entry?.isDirectory == true)
}

private fun BrowserUiState.Success.locationZipBase(internalLabel: String): String {
    val crumb = crumbs(internalLabel).lastOrNull() ?: return ""
    return if (crumb.place == Place.InArchive("")) zipBaseOf(crumb.label, isDirectory = false) else crumb.label
}
