package com.doggy.clip_manager.feature.browser

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BrowserViewModelRestoreTest {
    private val viewModels = mutableListOf<BrowserViewModel>()

    @After
    fun finishViewModelsWhileMainIsStillTheTestDispatcher() = runBlocking {
        viewModels.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() }
    }

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var home: File
    private lateinit var movies: File
    private lateinit var pack: File

    @Before
    fun createFolders() {
        home = tempFolder.newFolder("restore-home")
        movies = File(home, "Movies").apply { mkdir() }
        File(movies, "clip.mp4").writeText("v")
        pack = File(movies, "pack.zip")
        ZipOutputStream(pack.outputStream()).use { zip ->
            listOf("docs/", "docs/inner/").forEach { zip.putNextEntry(ZipEntry(it)); zip.closeEntry() }
            zip.putNextEntry(ZipEntry("docs/inner/x.txt"))
            zip.write("x".toByteArray())
            zip.closeEntry()
        }
    }

    private fun TestScope.browse(saved: SavedStateHandle): BrowserViewModel {
        val viewModel = BrowserViewModel(TestDirFileRepository(home), ArchiveRepository(), InMemoryListingOptionsStore(), TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles, saved).also { viewModels += it }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.search.collect() }
        return viewModel
    }

    private fun afterProcessDeath(saved: SavedStateHandle): SavedStateHandle =
        SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) })

    private suspend fun BrowserViewModel.settled(): BrowserUiState.Success =
        uiState.first { it is BrowserUiState.Success } as BrowserUiState.Success

    @Test
    fun restore_bringsBackTheFolderAndItsSearch() = runTest {
        val saved = SavedStateHandle()
        val before = browse(saved)
        before.open(FileEntry(movies, isDirectory = true, isVideo = false))
        before.setSearch("clip")

        val after = browse(afterProcessDeath(saved))

        assertEquals(movies, after.settled().currentDir)
        assertEquals("clip", after.search.first { it != null }?.query)
    }

    @Test
    fun restore_bringsBackTheSearchFilters() = runTest {
        val filters = SearchFilters(setOf(EntryType.VIDEO, EntryType.COMIC), ModifiedWithin.WEEK, MinSize.MB_100)
        val saved = SavedStateHandle()
        val before = browse(saved)
        before.setSearch("")
        before.setSearchFilters(filters)

        val after = browse(afterProcessDeath(saved))

        val search = after.search.first { it != null }
        assertEquals("", search?.query)
        assertEquals(filters, search?.filters)
    }

    @Test
    fun restore_aFolderThatIsGoneStartsAtTheRootWithNoSearch() = runTest {
        val saved = SavedStateHandle()
        val before = browse(saved)
        before.open(FileEntry(movies, isDirectory = true, isVideo = false))
        before.setSearch("clip")
        movies.deleteRecursively()

        val after = browse(afterProcessDeath(saved))

        assertEquals(home, after.settled().currentDir)
        assertNull(after.search.value)
    }

    @Test
    fun restore_reopensAnArchiveAtItsInnerFolder() = runTest {
        val saved = SavedStateHandle()
        val before = browse(saved)
        before.open(FileEntry(movies, isDirectory = true, isVideo = false))
        before.openArchive(pack)
        before.uiState.first { (it as? BrowserUiState.Success)?.archive != null }
        before.open(FileEntry(File(pack, "docs"), isDirectory = true, isVideo = false))

        val after = browse(afterProcessDeath(saved))

        val restored = after.uiState.first { (it as? BrowserUiState.Success)?.archive?.path == "docs" } as BrowserUiState.Success
        assertEquals(movies, restored.currentDir)
        assertEquals(listOf("inner"), restored.entries.map { it.file.name })
    }
}
