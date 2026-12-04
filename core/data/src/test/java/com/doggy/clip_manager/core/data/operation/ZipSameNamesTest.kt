package com.doggy.clip_manager.core.data.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import java.util.zip.ZipFile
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
class ZipSameNamesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val operations = FileOperationRepository(context, ArchiveRepository())

    @Before
    fun registerProvider() {
        TestMediaContentProvider.reset()
        Robolectric.buildContentProvider(TestMediaContentProvider::class.java).create(TestMediaContentProvider.AUTHORITY)
    }

    @After
    fun resetProvider() {
        TestMediaContentProvider.reset()
    }

    private fun contentsOf(zip: File): Map<String, String> =
        ZipFile(zip).use { file -> file.entries().toList().associate { it.name to file.getInputStream(it).readBytes().decodeToString() } }

    @Test
    fun zip_ofFilesWithTheSameNameFromTwoFolders_keepsBothUnderDistinctNames() = runTest {
        val first = File(tempFolder.newFolder("a"), "clip.mp4").apply { writeText("from a") }
        val second = File(tempFolder.newFolder("b"), "clip.mp4").apply { writeText("from b") }
        val target = File(tempFolder.newFolder("out"), "clips.zip")

        operations.zip(listOf(FileOperationSource.Local(first), FileOperationSource.Local(second)), target).getOrThrow()

        assertEquals(mapOf("clip.mp4" to "from a", "clip (2).mp4" to "from b"), contentsOf(target))
    }

    @Test
    fun zip_ofMediaItemsWithTheSameName_keepsEachOnesBytes() = runTest {
        val first = TestMediaContentProvider.register("one", "IMG_0001.jpg", "first photo".toByteArray())
        val second = TestMediaContentProvider.register("two", "IMG_0001.jpg", "second photo".toByteArray())
        val target = File(tempFolder.newFolder("out"), "photos.zip")

        operations.zip(
            listOf(FileOperationSource.Content(first.toString(), "IMG_0001.jpg"), FileOperationSource.Content(second.toString(), "IMG_0001.jpg")),
            target,
        ).getOrThrow()

        assertEquals(mapOf("IMG_0001.jpg" to "first photo", "IMG_0001 (2).jpg" to "second photo"), contentsOf(target))
    }

    @Test
    fun zip_ofTwoFoldersWithTheSameName_keepsBothTrees() = runTest {
        val first = tempFolder.newFolder("x", "album").also { File(it, "1.txt").writeText("x1") }
        val second = tempFolder.newFolder("y", "album").also { File(it, "1.txt").writeText("y1") }
        val target = File(tempFolder.newFolder("out"), "albums.zip")

        operations.zip(listOf(FileOperationSource.Local(first), FileOperationSource.Local(second)), target).getOrThrow()

        assertEquals(mapOf("album/1.txt" to "x1", "album (2)/1.txt" to "y1"), contentsOf(target).filterKeys { !it.endsWith("/") })
    }
}
