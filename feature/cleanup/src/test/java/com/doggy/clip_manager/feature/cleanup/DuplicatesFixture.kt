package com.doggy.clip_manager.feature.cleanup

import androidx.lifecycle.SavedStateHandle
import com.doggy.clip_manager.core.data.repository.StoredFileRepository
import com.doggy.clip_manager.core.model.StoredFile
import com.doggy.clip_manager.core.model.StoredFileQuery
import com.doggy.clip_manager.core.testing.repository.TestFileRepository
import com.doggy.clip_manager.core.testing.repository.TestStoredFileRepository
import java.io.File
import java.io.InputStream
import java.util.concurrent.CountDownLatch

internal const val OVER_A_MEGABYTE = 1_100_000

internal class DuplicatesFixture(private val root: File) {
    var failure: Throwable? = null
    var held: CountDownLatch? = null
    var holdAfterReads = Int.MAX_VALUE
    private val later = CountDownLatch(1)

    @Volatile
    var reads = 0
        private set

    fun release() = later.countDown()

    private val device = object : StoredFileRepository {
        override suspend fun find(query: StoredFileQuery): Result<List<StoredFile>> {
            val files = root.walk().onEnter { it.name != ".clip_trash" }.filter { it.isFile }
            return TestStoredFileRepository(files.map { StoredFile(it, it.length(), it.lastModified()) }.toList(), failure).find(query)
        }
    }

    private val scanner = object : DuplicateScanner(device) {
        override fun read(file: File): InputStream {
            held?.await()
            if (reads >= holdAfterReads) later.await()
            reads++
            return super.read(file)
        }
    }

    fun largeFiles(savedState: SavedStateHandle) = CleanupViewModel(device, TestFileRepository(root), savedState)

    fun duplicates(savedState: SavedStateHandle = SavedStateHandle()) = DuplicatesViewModel(scanner, TestFileRepository(root), savedState)

    fun file(path: String, seed: Int, day: Long = 1, sizeBytes: Int = OVER_A_MEGABYTE): File = File(root, path).also {
        it.parentFile?.mkdirs()
        it.writeBytes(ByteArray(sizeBytes) { index -> (index * seed + seed).toByte() })
        it.setLastModified(day * 86_400_000L)
    }
}
