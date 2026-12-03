package com.doggy.clip_manager.core.data.repository

import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.StorageVolume
import kotlinx.coroutines.flow.StateFlow
import java.io.File

interface FileRepository {
    val rootDir: File

    val removableVolumes: StateFlow<List<StorageVolume>>

    suspend fun list(dir: File): List<FileEntry>
}
