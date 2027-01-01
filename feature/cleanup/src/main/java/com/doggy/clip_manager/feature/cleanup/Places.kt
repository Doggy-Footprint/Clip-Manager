package com.doggy.clip_manager.feature.cleanup

import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.model.holding
import java.io.File
import kotlinx.coroutines.flow.StateFlow

private const val DOWNLOADS = "Download"

internal class Places(private val root: File, private val removableVolumes: StateFlow<List<StorageVolume>>) {
    val keepFirst: Comparator<FileCopy> =
        compareBy({ isHidden(it.file) }, { isInDownloads(it.file) }, { it.modifiedMillis }, { it.file.path })

    fun folderOf(file: File): String {
        val volume = removableVolumes.value.holding(file)
        val folders = file.parent.orEmpty().removePrefix((volume?.root ?: root).path).trim('/')
        return listOfNotNull(volume?.label, folders.ifEmpty { null }).joinToString("/")
    }

    private fun isHidden(file: File): Boolean = foldersAndName(file).any { it.startsWith(".") }

    private fun isInDownloads(file: File): Boolean = foldersAndName(file).first().equals(DOWNLOADS, ignoreCase = true)

    private fun foldersAndName(file: File): List<String> =
        file.path.removePrefix((removableVolumes.value.holding(file)?.root ?: root).path).trim('/').split('/')
}
