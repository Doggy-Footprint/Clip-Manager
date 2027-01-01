package com.doggy.clip_manager.feature.collections

import androidx.lifecycle.SavedStateHandle
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.repository.StoredFileRepository
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.model.StoredFile
import com.doggy.clip_manager.core.model.StoredFileQuery
import com.doggy.clip_manager.core.testing.repository.TestFileRepository
import com.doggy.clip_manager.core.testing.repository.TestStoredFileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal class CollectionsFixture(private val root: File) {
    private val index = TestStoredFileRepository()
    val volumes = MutableStateFlow(emptyList<StorageVolume>())
    var failure: Throwable? by index::failure

    private val onDisk = object : StoredFileRepository {
        override suspend fun find(query: StoredFileQuery): Result<List<StoredFile>> {
            index.files = root.walk().filter { it.isFile }.map { StoredFile(it, it.length(), it.lastModified()) }.toList()
            return index.find(query)
        }
    }

    fun viewModel(savedState: SavedStateHandle = SavedStateHandle(), stored: StoredFileRepository = onDisk) =
        CollectionsViewModel(stored, TestFileRepository(root, removableVolumes = volumes), ArchiveRepository(), savedState)

    fun file(path: String, modifiedMillis: Long = System.currentTimeMillis()): File = File(root, path).also {
        it.parentFile?.mkdirs()
        it.writeText(path)
        it.setLastModified(modifiedMillis)
    }
}

internal fun zipOf(zip: File, vararg entries: Pair<String, ByteArray>): File = zip.also {
    ZipOutputStream(it.outputStream()).use { out ->
        for ((name, content) in entries) {
            out.putNextEntry(ZipEntry(name))
            out.write(content)
            out.closeEntry()
        }
    }
}
