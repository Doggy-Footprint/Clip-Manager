package com.doggy.clip_manager.feature.cleanup

import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.model.holding
import java.io.File
import kotlinx.coroutines.flow.StateFlow

internal class Places(private val root: File, private val removableVolumes: StateFlow<List<StorageVolume>>) {
    fun folderOf(file: File): String {
        val volume = removableVolumes.value.holding(file)
        val folders = file.parent.orEmpty().removePrefix((volume?.root ?: root).path).trim('/')
        return listOfNotNull(volume?.label, folders.ifEmpty { null }).joinToString("/")
    }
}
