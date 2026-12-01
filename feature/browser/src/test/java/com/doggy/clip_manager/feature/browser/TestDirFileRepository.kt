package com.doggy.clip_manager.feature.browser

import com.doggy.clip_manager.core.data.FileListing
import com.doggy.clip_manager.core.data.repository.FileRepository
import com.doggy.clip_manager.core.model.StorageVolume
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

class TestDirFileRepository(
    override val rootDir: File,
    override val removableVolumes: MutableStateFlow<List<StorageVolume>> = MutableStateFlow(emptyList()),
) : FileRepository {
    override suspend fun list(dir: File) = FileListing.list(dir)
}
