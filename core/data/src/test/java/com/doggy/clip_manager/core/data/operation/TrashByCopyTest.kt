package com.doggy.clip_manager.core.data.operation

import android.content.Context
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import java.nio.file.Path
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class FileOfAnotherVolume(file: File, private val afterTheCopy: () -> Unit = {}) : File(file.path) {
    private var listings = 0
    private var copied = false

    private fun copyIsDone() {
        if (!copied) afterTheCopy()
        copied = true
    }

    override fun renameTo(dest: File): Boolean = false

    override fun listFiles(): Array<File>? {
        if (listings++ > 0) copyIsDone()
        return super.listFiles()
    }

    override fun toPath(): Path {
        copyIsDone()
        return super.toPath()
    }

    override fun delete(): Boolean {
        copyIsDone()
        return super.delete()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrashByCopyTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val repository by lazy { TrashRepository(context, ArchiveRepository()) { System.currentTimeMillis() } }

    private suspend fun delete(source: File) = repository.delete(listOf(FileOperationSource.Local(source))).single()

    private fun payloadOf(outcome: TrashOutcome) =
        File(Environment.getExternalStorageDirectory(), ".clip_trash/${(outcome as TrashOutcome.Trashed).entry.id}")

    @Test
    fun aFolder_goesToTheTrashWhole() = runTest {
        val folder = tempFolder.newFolder("album")
        File(folder, "deep/empty").mkdirs()
        File(folder, "deep/b.jpg").writeText("b")

        val payload = payloadOf(delete(FileOfAnotherVolume(folder)))

        assertFalse(folder.exists())
        assertEquals("b", File(payload, "deep/b.jpg").readText())
        assertTrue(File(payload, "deep/empty").isDirectory)
    }

    @Test
    fun aFolderThatCannotBeReadWhole_staysAndNothingIsListed() = runTest {
        val folder = tempFolder.newFolder("album")
        File(folder, "a.jpg").writeText("a")
        val closed = File(folder, "closed").apply { mkdir() }
        File(closed, "b.jpg").writeText("b")
        closed.setReadable(false)

        val outcome = try {
            delete(FileOfAnotherVolume(folder))
        } finally {
            closed.setReadable(true)
        }

        assertTrue("$outcome", outcome is TrashOutcome.Failed)
        assertEquals(setOf("a.jpg", "closed/b.jpg"), folder.walk().filter { it.isFile }.map { it.relativeTo(folder).path }.toSet())
        assertTrue(repository.list().isEmpty())
    }

    @Test
    fun aFileThatArrivesDuringTheCopy_staysWhereItIs() = runTest {
        val folder = tempFolder.newFolder("album")
        File(folder, "a.jpg").writeText("a")
        val arrives = File(folder, "late.jpg")

        val payload = payloadOf(delete(FileOfAnotherVolume(folder) { arrives.writeText("late") }))

        assertEquals("late", arrives.readText())
        assertEquals(listOf("late.jpg"), folder.list()?.toList())
        assertEquals(listOf("a.jpg"), payload.list()?.toList())
    }

    @Test
    fun aFileThatChangesDuringTheCopy_isNotDeleted() = runTest {
        val note = tempFolder.newFile("note.txt").apply { writeText("first") }

        val outcome = delete(FileOfAnotherVolume(note) { note.appendText(" and second") })

        assertEquals("first and second", note.readText())
        assertTrue("$outcome", outcome is TrashOutcome.Failed)
        assertTrue(repository.list().isEmpty())
    }
}
