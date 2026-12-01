package com.doggy.clip_manager.feature.sidelayer

import com.doggy.clip_manager.core.data.FileListing
import com.doggy.clip_manager.core.data.repository.FileRepository
import java.io.File

class TestDirFileRepository(override val rootDir: File) : FileRepository {
    override suspend fun list(dir: File) = FileListing.list(dir)
}
