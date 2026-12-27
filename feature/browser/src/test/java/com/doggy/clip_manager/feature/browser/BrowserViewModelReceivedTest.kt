package com.doggy.clip_manager.feature.browser

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveFailure
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.util.awaitRunningMain
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
class BrowserViewModelReceivedTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()
    private val viewModels = mutableListOf<BrowserViewModel>()
    private val viewerCache: File get() = File(context.cacheDir, "viewer_cache")
    private lateinit var home: File
    private lateinit var movies: File
    private lateinit var sender: File

    @Before
    fun createFolders() {
        Robolectric.buildContentProvider(SentFilesProvider::class.java).create(SentFilesProvider.AUTHORITY)
        home = tempFolder.newFolder("received-home")
        movies = File(home, "Movies").apply { mkdir() }
        File(movies, "clip.mp4").writeText("clip")
        sender = tempFolder.newFolder("sender-private")
    }

    @After
    fun endViewModels() {
        SentFilesProvider.forgetAll()
        val jobs = viewModels.map { it.viewModelScope.coroutineContext.job.apply { cancel() } }
        awaitRunningMain(10_000) { jobs.all { it.isCompleted } }
    }

    private fun browse(saved: SavedStateHandle = SavedStateHandle()): BrowserViewModel {
        val files = LocalFiles(SourceReader(context, archives)::localFile)
        val viewModel = BrowserViewModel(TestDirFileRepository(home), archives, InMemoryListingOptionsStore(), TestFileInfoRepository(), TestMediaIdentityRepository(), files, saved)
        viewModels += viewModel
        viewModel.viewModelScope.launch { viewModel.uiState.collect() }
        return viewModel
    }

    private fun BrowserViewModel.shown(): BrowserUiState.Success? = uiState.value as? BrowserUiState.Success

    private fun BrowserViewModel.inMovies(): BrowserViewModel = apply {
        awaitRunningMain(5_000) { shown() != null }
        open(FileEntry(movies, isDirectory = true, isVideo = false))
        awaitRunningMain(5_000) { shown()?.currentDir == movies }
    }

    private fun BrowserViewModel.inside(path: String = ""): BrowserUiState.Success {
        awaitRunningMain(10_000) { shown()?.archive?.path == path }
        return checkNotNull(shown())
    }

    private fun BrowserViewModel.outsideTheArchive(): BrowserUiState.Success {
        awaitRunningMain(5_000) { shown()?.let { it.archive == null && it.entries.isNotEmpty() } == true }
        return checkNotNull(shown())
    }

    private fun zipOf(dir: File, name: String, entries: Map<String, String>): File {
        val target = File(dir, name)
        ZipOutputStream(target.outputStream()).use { out ->
            entries.forEach { (path, text) ->
                out.putNextEntry(ZipEntry(path))
                out.write(text.toByteArray())
                out.closeEntry()
            }
        }
        return target
    }

    private fun sent(id: String, file: File): FileOperationSource.Content =
        FileOperationSource.Content(SentFilesProvider.send(id, file).toString(), file.name)

    private fun photosZip(): FileOperationSource.Content =
        sent("photos", zipOf(sender, "photos.zip", mapOf("a.png" to "a", "notes/b.txt" to "b")))

    private fun cachedFiles(): List<File> = viewerCache.walkTopDown().filter { it.isFile }.toList()

    private fun names(state: BrowserUiState.Success): Set<String> = state.entries.map { it.file.name }.toSet()

    @Test
    fun openReceived_aSentZip_listsItsCopyWhileTheUserStaysInTheirFolder() {
        val photos = photosZip()
        val viewModel = browse().inMovies()

        viewModel.openReceived(photos)

        val inside = viewModel.inside()
        assertEquals(movies, inside.currentDir)
        assertEquals(setOf("a.png", "notes"), names(inside))
        assertEquals(photos, inside.archive?.source)
        assertTrue(inside.archive?.readOnly == true)
        assertTrue(inside.archive?.archive?.startsWith(viewerCache) == true)
    }

    @Test
    fun navigateUp_fromTheRootOfASentZip_returnsToTheFolderTheUserWasIn() {
        val viewModel = browse().inMovies()
        viewModel.openReceived(photosZip())
        val root = viewModel.inside()
        viewModel.open(root.entries.first { it.isDirectory })
        assertEquals(setOf("b.txt"), names(viewModel.inside("notes")))

        viewModel.navigateUp()
        viewModel.inside()
        viewModel.navigateUp()

        val back = viewModel.outsideTheArchive()
        assertEquals(movies, back.currentDir)
        assertEquals(setOf("clip.mp4"), names(back))
    }

    @Test
    fun cancelArchiveOpening_whileASentZipIsCopying_staysInTheFolderAndLeavesNoCopy() {
        val fifo = File(sender, "endless.zip")
        check(ProcessBuilder("mkfifo", fifo.path).start().waitFor() == 0)
        val endless = sent("endless", fifo)
        val feeding = AtomicBoolean(true)
        val feeder = thread(isDaemon = true) { feedUntilStopped(fifo, feeding) }
        try {
            val viewModel = browse().inMovies()
            viewModel.openReceived(endless)
            awaitRunningMain(10_000) { cachedFiles().sumOf { it.length() } > BYTES_COPIED_BEFORE_CANCEL }
            assertEquals(OpeningArchive(endless, ""), viewModel.openingArchive.value)

            viewModel.cancelArchiveOpening()

            awaitRunningMain(5_000) { cachedFiles().isEmpty() }
            assertNull(viewModel.openingArchive.value)
            assertNull(viewModel.archiveError.value)
            assertEquals(movies, viewModel.outsideTheArchive().currentDir)
        } finally {
            feeding.set(false)
            feeder.join(10_000)
        }
    }

    @Test
    fun openReceived_aZipWithAReadablePath_opensInItsFolderLikeATappedZip() {
        val trips = File(home, "Trips").apply { mkdir() }
        val pack = zipOf(trips, "pack.zip", mapOf("a.png" to "a"))
        val viewModel = browse().inMovies()

        viewModel.openReceived(FileOperationSource.Local(pack))

        val inside = viewModel.inside()
        assertEquals(trips, inside.currentDir)
        assertEquals(pack, inside.archive?.archive)
        assertEquals(false, inside.archive?.readOnly)
        viewModel.navigateUp()
        assertEquals(setOf("pack.zip"), names(viewModel.outsideTheArchive()))
    }

    @Test
    fun openReceived_aUriTheSenderNoLongerServes_reportsItAndStaysInTheFolder() {
        val gone = FileOperationSource.Content(SentFilesProvider.uri("gone").toString(), "gone.zip")
        val viewModel = browse().inMovies()

        viewModel.openReceived(gone)

        awaitRunningMain(5_000) { viewModel.archiveError.value != null }
        assertNull(viewModel.openingArchive.value)
        assertEquals(movies, viewModel.outsideTheArchive().currentDir)
    }

    @Test
    fun openReceived_aFileThatIsNotAZip_reportsItAndStaysInTheFolder() {
        val fake = sent("fake", File(sender, "fake.zip").apply { writeText("not a zip") })
        val viewModel = browse().inMovies()

        viewModel.openReceived(fake)

        awaitRunningMain(5_000) { viewModel.archiveError.value != null }
        assertEquals(ArchiveFailure.CORRUPT.message, viewModel.archiveError.value)
        assertEquals(movies, viewModel.outsideTheArchive().currentDir)
    }

    @Test
    fun openReceived_anEncryptedSentZip_asksForThePasswordThenOpensTheCopyReadOnly() {
        val fixture = File(sender, "secret.zip")
        javaClass.getResourceAsStream("/archives/secret.zip").use { input ->
            fixture.outputStream().use { output -> checkNotNull(input).copyTo(output) }
        }
        val secret = sent("secret", fixture)
        val viewModel = browse().inMovies()

        viewModel.openReceived(secret)
        awaitRunningMain(5_000) { viewModel.passwordRequest.value != null }
        assertEquals(secret, viewModel.passwordRequest.value)
        viewModel.submitArchivePassword("route-secret".toCharArray())

        val inside = viewModel.inside()
        assertEquals(movies, inside.currentDir)
        assertEquals(setOf("inside.txt"), names(inside))
        assertEquals(secret, inside.archive?.source)
        assertTrue(inside.archive?.readOnly == true)
    }

    @Test
    fun restore_afterProcessDeathInsideASentZip_copiesItAgainAndKeepsTheFolder() {
        val photos = photosZip()
        val saved = SavedStateHandle()
        val before = browse(saved).inMovies()
        before.openReceived(photos)
        before.open(before.inside().entries.first { it.isDirectory })
        before.inside("notes")

        val after = browse(SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) }))

        val restored = after.inside("notes")
        assertEquals(movies, restored.currentDir)
        assertEquals(photos, restored.archive?.source)
        assertEquals(setOf("b.txt"), names(restored))
    }

    private fun feedUntilStopped(fifo: File, feeding: AtomicBoolean) {
        val chunk = ByteArray(64 * 1024)
        try {
            FileOutputStream(fifo).use { out ->
                while (feeding.get()) out.write(chunk)
            }
        } catch (_: IOException) {
        }
    }

    private companion object {
        const val BYTES_COPIED_BEFORE_CANCEL = 4L * 1024 * 1024
    }
}
