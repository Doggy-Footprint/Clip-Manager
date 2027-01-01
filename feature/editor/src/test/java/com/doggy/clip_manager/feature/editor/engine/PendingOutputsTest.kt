package com.doggy.clip_manager.feature.editor.engine

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val KILLED_EDIT = ".0a1b2c3d-0000-4000-8000-00000000abcd.clip-edit"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PendingOutputsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val names get() = folder.root.list().orEmpty().toSet()

    @Test
    fun workThatThrows_leavesNothingBehind() {
        assertThrows(IOException::class.java) {
            runBlocking {
                PendingOutputs.use(context, folder.root) { pending, _ ->
                    pending.writeText("half")
                    throw IOException("disk went away")
                }
            }
        }

        assertEquals(emptySet<String>(), names)
    }

    @Test
    fun aFileLeftByAKilledApp_isDeletedOnTheNextStart() {
        folder.newFile("clip.mp4")
        recordFromAKilledApp(folder.newFile(KILLED_EDIT))

        PendingOutputs.discardLeftovers(context)

        assertEquals(setOf("clip.mp4"), names)
    }

    @Test
    fun theWorkFolderOfAKilledApp_isDeletedOnTheNextStartAndTheRestOfTheCacheStays() {
        val leftover = File(context.cacheDir, "editor_job_0a1b2c3d-0000-4000-8000-00000000abcd").apply { mkdirs() }
        leftover.resolve("segment_0.mp4").writeText("half")
        val other = File(context.cacheDir, "thumbnail").apply { writeText("other") }

        PendingOutputs.discardLeftovers(context)

        assertEquals(false to true, leftover.exists() to other.exists())
    }

    @Test
    fun aRecordThatNamesAnotherFile_neverDeletesIt() {
        recordFromAKilledApp(folder.newFile("clip.mp4"))

        PendingOutputs.discardLeftovers(context)

        assertEquals(setOf("clip.mp4"), names)
    }

    @Test
    fun aFileThatIsBeingWritten_survivesTheCleanup() = runBlocking {
        PendingOutputs.use(context, folder.root) { pending, _ ->
            pending.writeText("half")
            PendingOutputs.discardLeftovers(context)
            assertEquals("half", pending.readText())
        }
    }

    @Test
    fun aNameTakenWhileSaving_isLeftAloneAndTheNextOneIsUsed() {
        val taken = folder.newFile("clip_edit.mp4").apply { writeText("other") }
        val finished = folder.newFile("finished").apply { writeText("edit") }
        val free = File(folder.root, "clip_edit_1.mp4")
        val offered = ArrayDeque(listOf(taken, free))

        assertEquals(free, saveAsNewFile(finished) { offered.removeFirst() })
        assertEquals("other" to "edit", taken.readText() to free.readText())
    }

    private fun recordFromAKilledApp(leftover: File) {
        File(context.noBackupFilesDir, "pending-edits").apply { mkdirs() }.resolve(KILLED_EDIT).writeText(leftover.path)
    }
}
