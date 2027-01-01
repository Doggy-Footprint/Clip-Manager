package com.doggy.clip_manager.core.data.operation

import android.content.Context
import android.database.sqlite.SQLiteFullException
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrashArchiveEntryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var archive: File
    private val item get() = FileOperationSource.Archived(archive, "inside.txt")

    @Before
    fun buildAnArchive() {
        val entries = mapOf("inside.txt" to "precious".toByteArray(), "other.txt" to "other".toByteArray())
        archive = ArchiveFixtures.buildZip(File(tempFolder.newFolder("zips"), "source.zip"), entries)
    }

    private fun trash(archives: ArchiveRepository = ArchiveRepository(), onResolve: suspend () -> Unit): TrashRepository {
        val identities = object : MediaIdentityRepository {
            override suspend fun resolve(path: String): String? {
                onResolve()
                return null
            }

            override suspend fun onMoved(from: String, to: String) = Unit
        }
        return TrashRepository(ApplicationProvider.getApplicationContext<Context>(), archives, identities) { System.currentTimeMillis() }
    }

    private suspend fun archivedNames() = ArchiveRepository().list(archive, "").entries.map { it.path }

    private suspend fun assertOnlyTheTrashHoldsTheItem(repository: TrashRepository) {
        assertEquals(listOf("other.txt"), archivedNames())
        assertEquals("precious", repository.restore(repository.list().single().id).getOrThrow().readText())
    }

    @Test
    fun delete_whenTheIdentityOfTheArchiveCannotBeStored_keepsTheItemInTheTrash_andLogsWhy() = runTest {
        val storageFull = SQLiteFullException("database or disk is full")
        val repository = trash { throw storageFull }

        val outcome = repository.delete(listOf(item)).single()

        assertTrue("$outcome", outcome is TrashOutcome.Trashed)
        assertOnlyTheTrashHoldsTheItem(repository)
        assertTrue("the failure is not in the log", ShadowLog.getLogs().any { it.throwable === storageFull })
    }

    @Test
    fun delete_cancelledWhileTheArchiveIsReplaced_keepsTheItemInTheTrash() = runTest {
        lateinit var deletion: Job
        val cancelsWhenReplacing = object : ArchiveRepository() {
            override fun beforeReplace(completed: File, original: File) = deletion.cancel()
        }
        val repository = trash(cancelsWhenReplacing) { currentCoroutineContext().ensureActive() }

        deletion = launch { repository.delete(listOf(item)) }
        deletion.join()

        assertTrue(deletion.isCancelled)
        assertOnlyTheTrashHoldsTheItem(repository)
    }

    @Test
    fun delete_whenTheArchiveCannotBeReplaced_keepsTheItemInTheArchiveOnly() = runTest {
        val cannotReplace = object : ArchiveRepository() {
            override fun beforeReplace(completed: File, original: File): Unit = throw IOException("read-only")
        }
        val repository = trash(cannotReplace) {}

        val outcome = repository.delete(listOf(item)).single()

        assertTrue("$outcome", outcome is TrashOutcome.Failed)
        assertEquals(setOf("inside.txt", "other.txt"), archivedNames().toSet())
        assertTrue(repository.list().isEmpty())
    }
}
