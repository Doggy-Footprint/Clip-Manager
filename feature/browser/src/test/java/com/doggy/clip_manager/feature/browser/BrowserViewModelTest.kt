package com.doggy.clip_manager.feature.browser

import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.ListingOptions
import com.doggy.clip_manager.core.data.SortKey
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestFileRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class BrowserViewModelTest {
    private val viewModels = mutableListOf<BrowserViewModel>()

    @After
    fun finishViewModelsWhileMainIsStillTheTestDispatcher() = runBlocking {
        viewModels.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() }
    }

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val root = File("/storage")
    private val movies = File(root, "Movies")
    private val archiveRepository = ArchiveRepository()
    private val store = InMemoryListingOptionsStore()
    private val repository = TestFileRepository(
        rootDir = root,
        entriesByDir = mapOf(
            root to listOf(
                FileEntry(File(root, "small.bin"), isDirectory = false, isVideo = false, sizeBytes = 10),
                FileEntry(File(root, "big.bin"), isDirectory = false, isVideo = false, sizeBytes = 900),
                FileEntry(movies, isDirectory = true, isVideo = false),
                FileEntry(File(root, ".secret"), isDirectory = false, isVideo = false, sizeBytes = 1),
            ),
            movies to listOf(FileEntry(File(movies, "a.ts"), isDirectory = false, isVideo = true)),
        ),
    )

    private fun BrowserViewModel.names(): List<String> = (uiState.value as BrowserUiState.Success).entries.map { it.file.name }

    @Test
    fun open_directory_listsChildrenAndLeavesRoot() = runTest {
        val viewModel = BrowserViewModel(repository, archiveRepository, store, TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles).also { viewModels += it }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

        viewModel.open(FileEntry(movies, isDirectory = true, isVideo = false))

        val state = viewModel.uiState.value as BrowserUiState.Success
        assertEquals(movies, state.currentDir)
        assertFalse(state.isAtRoot)
        assertEquals(listOf("a.ts"), state.entries.map { it.file.name })
    }

    @Test
    fun navigateUp_atRoot_returnsFalse() = runTest {
        val viewModel = BrowserViewModel(repository, archiveRepository, store, TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles).also { viewModels += it }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

        assertFalse(viewModel.navigateUp())
        assertTrue((viewModel.uiState.value as BrowserUiState.Success).isAtRoot)
    }

    @Test
    fun navigateUp_fromChild_returnsToRoot() = runTest {
        val viewModel = BrowserViewModel(repository, archiveRepository, store, TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles).also { viewModels += it }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        viewModel.open(FileEntry(movies, isDirectory = true, isVideo = false))

        assertTrue(viewModel.navigateUp())
        assertEquals(root, (viewModel.uiState.value as BrowserUiState.Success).currentDir)
    }

    @Test
    fun listing_usesStoredOptionsAndKeepsFoldersFirst() = runTest {
        store.stored = ListingOptions(sort = SortKey.SIZE, descending = true)
        val viewModel = BrowserViewModel(repository, archiveRepository, store, TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles).also { viewModels += it }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

        assertEquals(listOf("Movies", "big.bin", "small.bin"), viewModel.names())
        assertEquals(store.stored, (viewModel.uiState.value as BrowserUiState.Success).options)
    }

    @Test
    fun setOptions_resortsTheListingAndSavesTheChoice() = runTest {
        val viewModel = BrowserViewModel(repository, archiveRepository, store, TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles).also { viewModels += it }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        assertEquals(listOf("Movies", "big.bin", "small.bin"), viewModel.names())

        viewModel.setOptions(ListingOptions(sort = SortKey.SIZE))

        assertEquals(listOf("Movies", "small.bin", "big.bin"), viewModel.names())
        assertEquals(ListingOptions(sort = SortKey.SIZE), store.stored)
    }

    @Test
    fun setLayout_reachesTheUiStateAndIsSaved() = runTest {
        val viewModel = BrowserViewModel(repository, archiveRepository, store, TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles).also { viewModels += it }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

        viewModel.setLayout(EntryLayout.GRID)

        assertEquals(EntryLayout.GRID, (viewModel.uiState.value as BrowserUiState.Success).layout)
        assertEquals(EntryLayout.GRID, store.layout)
    }

    @Test
    fun setOptions_showHidden_revealsDotEntriesAndSavesTheChoice() = runTest {
        val viewModel = BrowserViewModel(repository, archiveRepository, store, TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles).also { viewModels += it }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        assertFalse(".secret" in viewModel.names())

        viewModel.setOptions(ListingOptions(showHidden = true))

        assertEquals(listOf("Movies", ".secret", "big.bin", "small.bin"), viewModel.names())
        assertTrue(store.stored.showHidden)
    }

    @Test
    fun navigateUp_endsTheSearchOfTheFolderItLeaves() = runTest {
        val viewModel = BrowserViewModel(repository, archiveRepository, store, TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles).also { viewModels += it }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.search.collect() }
        viewModel.open(FileEntry(movies, isDirectory = true, isVideo = false))
        viewModel.setSearch("")
        viewModel.search.first { it != null }

        assertTrue(viewModel.navigateUp())

        assertEquals(root, (viewModel.uiState.value as BrowserUiState.Success).currentDir)
        assertNull(viewModel.search.first { it == null })
    }
}
