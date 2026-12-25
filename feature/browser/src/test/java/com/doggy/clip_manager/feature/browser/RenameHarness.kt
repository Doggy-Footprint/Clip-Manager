package com.doggy.clip_manager.feature.browser

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.repository.TestMetadataStore
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow

internal class RenameHarness(private val root: File) {
    val metadata = TestMetadataStore()
    val volumes = MutableStateFlow(emptyList<StorageVolume>())
    var accessGranted = true
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val identities = TestMediaIdentityRepository(store = metadata)

    fun repository(reportFirst: Boolean = false, onMove: suspend (Int) -> Unit = {}) =
        FileOperationRepository(context, ArchiveRepository(), InterruptedIdentities(identities, reportFirst, onMove))

    fun renamer(reportFirst: Boolean = false, onMove: suspend (Int) -> Unit = {}) =
        BatchRenamer(repository(reportFirst, onMove), TestDirFileRepository(root, volumes), RenameJournals(context), StorageAccess { accessGranted })

    fun journals(): List<String> = File(context.noBackupFilesDir, "feature_browser_renames").list().orEmpty().toList()
}

private class InterruptedIdentities(
    private val real: MediaIdentityRepository,
    private val reportFirst: Boolean,
    private val onMove: suspend (Int) -> Unit,
) : MediaIdentityRepository by real {
    private var moves = 0

    override suspend fun onMoved(from: String, to: String) {
        if (reportFirst) real.onMoved(from, to)
        onMove(++moves)
        if (!reportFirst) real.onMoved(from, to)
    }
}

internal fun File.contents(): Map<String, String> =
    walkTopDown().filter { it.isFile }.associate { it.relativeTo(this).invariantSeparatorsPath to it.readText() }
