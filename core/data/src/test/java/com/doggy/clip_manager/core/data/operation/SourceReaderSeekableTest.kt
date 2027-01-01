package com.doggy.clip_manager.core.data.operation

import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import java.io.FileInputStream
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val MOVIE = "0123456789"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SourceReaderSeekableTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val reader = SourceReader(ApplicationProvider.getApplicationContext(), ArchiveRepository())

    @Before
    fun registerProvider() {
        TestMediaContentProvider.reset()
        Robolectric.buildContentProvider(TestMediaContentProvider::class.java).create(TestMediaContentProvider.AUTHORITY)
    }

    @After
    fun resetProvider() {
        TestMediaContentProvider.reset()
    }

    @Test
    fun aFileOfAnotherApp_isReadFromAnyPlaceByTwoReadersAtOnce() = runTest {
        val source = FileOperationSource.Content(TestMediaContentProvider.register("movie", "movie.mkv", MOVIE.toByteArray()).toString(), "movie.mkv")

        val first = checkNotNull(reader.openSeekable(source))
        val second = checkNotNull(reader.openSeekable(source))

        assertEquals("78", first.textAt(7, length = 2))
        assertEquals("12", second.textAt(1, length = 2))
        assertEquals("34", first.textAt(3, length = 2))
    }

    @Test
    fun aFileOnTheDevice_isReadFromAnyPlace() = runTest {
        val file = File(tempFolder.root, "movie.mkv").apply { writeText(MOVIE) }

        assertEquals("56", checkNotNull(reader.openSeekable(FileOperationSource.Local(file))).textAt(5, length = 2))
    }

    @Test
    fun aSourceWithoutAKnownSize_isNotSeekable() = runTest {
        val streamed = TestMediaContentProvider.registerWithoutKnownSize("stream", "stream.mkv", MOVIE.toByteArray())

        assertNull(reader.openSeekable(FileOperationSource.Content(streamed.toString(), "stream.mkv")))
    }

    @Test
    fun aFileInsideAnArchive_isNotSeekable() = runTest {
        val zip = ArchiveFixtures.buildZip(File(tempFolder.root, "movies.zip"), mapOf("movie.mkv" to MOVIE.toByteArray()))

        assertNull(reader.openSeekable(FileOperationSource.Archived(zip, "movie.mkv")))
    }

    @Test
    fun aFileThatCannotBeOpened_isLeftToTheReaderThatReportsWhy() = runTest {
        val gone = FileOperationSource.Content(TestMediaContentProvider.missingUri("gone").toString(), "gone.mkv")
        val denied = FileOperationSource.Content(TestMediaContentProvider.registerPermissionDenied("denied").toString(), "denied.mkv")

        assertNull(reader.openSeekable(gone))
        assertNull(reader.openSeekable(denied))
    }

    private fun ParcelFileDescriptor.textAt(position: Long, length: Int): String {
        val bytes = ByteArray(length)
        FileInputStream(fileDescriptor).channel.position(position)
        FileInputStream(fileDescriptor).read(bytes)
        return String(bytes)
    }
}
