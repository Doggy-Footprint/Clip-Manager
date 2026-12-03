package com.doggy.clip_manager.core.testing.repository

import com.doggy.clip_manager.core.data.repository.FileRepository
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.StorageVolume
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

class TestFileRepository(
    override val rootDir: File = File("/storage"),
    private val entriesByDir: Map<File, List<FileEntry>> = emptyMap(),
    override val removableVolumes: StateFlow<List<StorageVolume>> = MutableStateFlow(emptyList()),
) : FileRepository {
    override suspend fun list(dir: File): List<FileEntry> = entriesByDir[dir].orEmpty()
}
