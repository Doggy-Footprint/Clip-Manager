package com.doggy.clip_manager.core.data.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FileOperationRepositoryInspectTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val repository = FileOperationRepository(context, ArchiveRepository())

    @Before
    fun setUp() {
        TestMediaContentProvider.reset()
        Robolectric.buildContentProvider(TestMediaContentProvider::class.java).create(TestMediaContentProvider.AUTHORITY)
    }

    @After
    fun tearDown() {
        TestMediaContentProvider.reset()
    }

    @Test
    fun inspect_localFile_reportsSizeAndModifiedTime() = runTest {
        val file = tempFolder.newFile("clip.mp4").apply { writeBytes(ByteArray(321)) }
        file.setLastModified(1_700_000_000_000L)

        val facts = repository.inspect(FileOperationSource.Local(file))

        assertEquals(SourceFacts.FileFacts(321L, 1_700_000_000_000L), facts)
    }

    @Test
    fun inspect_localFolder_sumsEveryNestedFileAndCountsNestedFolders() = runTest {
        val root = tempFolder.newFolder("trip")
        File(root, "a.jpg").writeBytes(ByteArray(100))
        File(root, ".nomedia").writeBytes(ByteArray(3))
        val day1 = File(root, "day1").apply { mkdir() }
        File(day1, "b.mp4").writeBytes(ByteArray(1000))
        val raw = File(day1, "raw").apply { mkdir() }
        File(raw, "c.dng").writeBytes(ByteArray(20))
        File(root, "empty").mkdir()

        val facts = repository.inspect(FileOperationSource.Local(root)) as SourceFacts.FolderFacts

        assertEquals(1123L, facts.bytes)
        assertEquals(4, facts.files)
        assertEquals(3, facts.folders)
    }

    @Test
    fun inspect_contentUri_readsTheProviderSize() = runTest {
        val uri = TestMediaContentProvider.register("sized", "song.mp3", ByteArray(77))

        val facts = repository.inspect(FileOperationSource.Content(uri.toString(), "song.mp3"))

        assertEquals(SourceFacts.FileFacts(77L, null), facts)
    }

    @Test
    fun inspect_archivedEntries_useTheArchiveListing() = runTest {
        val archive = ArchiveFixtures.buildZip(
            File(tempFolder.root, "pack.zip"),
            mapOf("top.txt" to ByteArray(5), "docs/a.txt" to ByteArray(10), "docs/deep/b.txt" to ByteArray(7)),
        )

        val file = repository.inspect(FileOperationSource.Archived(archive, "top.txt"))
        val folder = repository.inspect(FileOperationSource.Archived(archive, "docs"))

        assertEquals(SourceFacts.FileFacts(5L, null), file)
        assertEquals(SourceFacts.FolderFacts(17L, 2, 1, null), folder)
    }
}
