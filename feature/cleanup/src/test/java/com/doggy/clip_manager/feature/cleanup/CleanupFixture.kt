package com.doggy.clip_manager.feature.cleanup

import androidx.lifecycle.SavedStateHandle
import com.doggy.clip_manager.core.data.repository.StoredFileRepository
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.model.StoredFile
import com.doggy.clip_manager.core.model.StoredFileQuery
import com.doggy.clip_manager.core.testing.repository.TestFileRepository
import com.doggy.clip_manager.core.testing.repository.TestStoredFileRepository
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

internal const val MEGABYTE = 1_000_000L

internal class CleanupFixture(private val root: File) {
    private val listed = CopyOnWriteArrayList<StoredFile>()
    val volumes = MutableStateFlow(emptyList<StorageVolume>())
    var failure: Throwable? = null
    var answers: CompletableDeferred<Unit>? = null

    private val device = object : StoredFileRepository {
        override suspend fun find(query: StoredFileQuery): Result<List<StoredFile>> {
            answers?.await()
            return TestStoredFileRepository(listed.filter { it.file.exists() }, failure).find(query)
        }
    }

    fun viewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        CleanupViewModel(device, TestFileRepository(root, removableVolumes = volumes), savedState)

    fun file(path: String, megabytes: Long): File = File(root, path).also {
        it.parentFile?.mkdirs()
        it.writeText(path)
        listed += StoredFile(it, megabytes * MEGABYTE, modifiedMillis = 0L)
    }
}
