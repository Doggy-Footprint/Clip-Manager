package com.doggy.clip_manager.feature.browser

import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.ListingOptions
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.repository.FileRepository
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class FolderSearchTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val root = File("/storage")
    private val movies = File(root, "Movies")
    private val trip = File(movies, "Trip2025")
    private val hidden = File(root, ".hidden")
    private val tree: Map<File, List<FileEntry>> = mapOf(
        root to listOf(folder(movies), file(File(root, "trip.mp4")), folder(hidden)),
        movies to listOf(file(File(movies, "notes.txt")), folder(trip)),
        trip to listOf(file(File(trip, "beach.jpg")), file(File(trip, "TRIP.txt"))),
        hidden to listOf(file(File(hidden, "trip.secret"))),
    )

    private fun folder(dir: File) = FileEntry(dir, isDirectory = true, isVideo = false)

    private fun file(file: File) = FileEntry(file, isDirectory = false, isVideo = false)

    private fun FolderSearch.paths(): List<String> = results.map { it.file.path }

    private val viewModels = mutableListOf<BrowserViewModel>()

    private fun browse(repository: FileRepository): BrowserViewModel =
        BrowserViewModel(repository, ArchiveRepository(), InMemoryListingOptionsStore(), TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles).also { viewModels += it }

    @After
    fun finishViewModelsWhileMainIsStillTheTestDispatcher() = runBlocking {
        viewModels.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() }
    }

    @Test
    fun search_matchesNamesInSubfoldersIgnoringCase_shallowFirst() = runTest {
        val done = searchFolder(root, "trip", ListingOptions()) { tree[it].orEmpty() }.last()

        assertEquals(listOf("/storage/trip.mp4", "/storage/Movies/Trip2025", "/storage/Movies/Trip2025/TRIP.txt"), done.paths())
        assertEquals(true, done.complete)
    }

    @Test
    fun search_hiddenEntriesFollowTheHiddenToggle() = runTest {
        val shown = searchFolder(root, "secret", ListingOptions(showHidden = true)) { tree[it].orEmpty() }.last()
        val filtered = searchFolder(root, "secret", ListingOptions()) { tree[it].orEmpty() }.last()

        assertEquals(listOf("/storage/.hidden/trip.secret"), shown.paths())
        assertEquals(emptyList<String>(), filtered.paths())
    }

    @Test
    fun search_streamsMatchesBeforeTheWalkFinishes() = runTest {
        val early = searchFolder(root, "trip", ListingOptions()) { dir ->
            if (dir == trip) awaitCancellation() else tree[dir].orEmpty()
        }.first { it.results.size == 2 }

        assertEquals(listOf("/storage/trip.mp4", "/storage/Movies/Trip2025"), early.paths())
        assertFalse(early.complete)
    }

    @Test
    fun search_anEmittedResultListKeepsItsEntriesWhileTheWalkGoesOn() = runTest {
        val emitted = searchFolder(root, "trip", ListingOptions()) { tree[it].orEmpty() }.toList()

        val all = listOf("/storage/trip.mp4", "/storage/Movies/Trip2025", "/storage/Movies/Trip2025/TRIP.txt")
        assertEquals(listOf(0, 1, 2, 3, 3).map { all.take(it) }, emitted.map { it.paths() })
    }

    private val documents = SearchFilters(types = setOf(EntryType.DOCUMENT))

    @Test
    fun search_anEmptyQueryWithAFilter_walksFoldersThatDoNotMatch() = runTest {
        val done = searchFolder(root, "", ListingOptions(), documents) { tree[it].orEmpty() }.last()

        assertEquals(listOf("/storage/Movies/notes.txt", "/storage/Movies/Trip2025/TRIP.txt"), done.paths())
        assertEquals(documents, done.filters)
        assertEquals(true, done.complete)
    }

    @Test
    fun search_theQueryAndTheFilterMustBothMatch() = runTest {
        val done = searchFolder(root, "trip*", ListingOptions(), documents) { tree[it].orEmpty() }.last()

        assertEquals(listOf("/storage/Movies/Trip2025/TRIP.txt"), done.paths())
    }

    @Test
    fun search_anEmptyQueryWithNoFilterReadsNothing() = runTest {
        val read = mutableListOf<File>()

        val done = searchFolder(root, "", ListingOptions()) { dir -> tree[dir].orEmpty().also { read += dir } }.last()

        assertEquals(emptyList<File>(), read)
        assertEquals(emptyList<String>(), done.paths())
    }

    @Test
    fun search_aFilteredSearchStreamsAndStopsWalkingWhenItIsClosed() = runTest {
        val cancelled = Channel<Unit>(Channel.UNLIMITED)
        val repository = object : FileRepository {
            override val rootDir = root
            override val removableVolumes = MutableStateFlow(emptyList<StorageVolume>())

            override suspend fun list(dir: File): List<FileEntry> {
                if (dir != trip) return tree[dir].orEmpty()
                try {
                    awaitCancellation()
                } finally {
                    cancelled.trySend(Unit)
                }
            }
        }
        val viewModel = browse(repository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.search.collect() }

        viewModel.setSearch("")
        viewModel.setSearchFilters(documents)
        val early = viewModel.search.first { it != null && it.results.isNotEmpty() }
        assertEquals(listOf("/storage/Movies/notes.txt"), early?.paths())
        assertEquals(false, early?.complete)

        viewModel.setSearch(null)
        cancelled.receive()
        assertEquals(null, viewModel.search.first { it == null })
    }

    @Test
    fun search_theNextSearchStartsWithNoFilter() = runTest {
        val viewModel = browse(TestDirFileRepository(tempFolder.newFolder("filter-home")))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.search.collect() }
        viewModel.setSearch("a")
        viewModel.setSearchFilters(documents)
        viewModel.search.first { it?.filters == documents }

        viewModel.setSearch(null)
        viewModel.setSearch("b")

        assertEquals(SearchFilters(), viewModel.search.first { it?.query == "b" }?.filters)
    }

    @Test
    fun search_aBurstOfKeystrokesStartsOneWalk() = runTest {
        val walks = AtomicInteger()
        val repository = object : FileRepository {
            override val rootDir = root
            override val removableVolumes = MutableStateFlow(emptyList<StorageVolume>())

            override suspend fun list(dir: File): List<FileEntry> {
                if (dir == root) walks.incrementAndGet()
                return tree[dir].orEmpty()
            }
        }
        val viewModel = browse(repository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.search.collect() }
        val keystrokeGapMs = 20L

        listOf("t", "tr", "tri", "trip").forEach { query ->
            viewModel.setSearch(query)
            Thread.sleep(keystrokeGapMs)
        }
        val done = viewModel.search.first { it != null && it.query == "trip" && it.complete }

        assertEquals(1, walks.get())
        assertEquals(listOf("/storage/trip.mp4", "/storage/Movies/Trip2025", "/storage/Movies/Trip2025/TRIP.txt"), done?.paths())
    }

    @Test
    fun search_newQueryOrClosingCancelsTheRunningWalk() = runTest {
        val reachedTrip = Channel<Unit>(Channel.UNLIMITED)
        val cancelled = Channel<Unit>(Channel.UNLIMITED)
        val repository = object : FileRepository {
            override val rootDir = root
            override val removableVolumes = MutableStateFlow(emptyList<StorageVolume>())

            override suspend fun list(dir: File): List<FileEntry> {
                if (dir != trip) return tree[dir].orEmpty()
                reachedTrip.trySend(Unit)
                try {
                    awaitCancellation()
                } finally {
                    cancelled.trySend(Unit)
                }
            }
        }
        val viewModel = browse(repository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.search.collect() }

        viewModel.setSearch("trip")
        reachedTrip.receive()
        viewModel.setSearch("notes")
        cancelled.receive()
        reachedTrip.receive()
        val notes = viewModel.search.first { it != null && it.query == "notes" && it.results.isNotEmpty() }
        assertEquals(listOf("/storage/Movies/notes.txt"), notes?.paths())

        viewModel.setSearch(null)
        cancelled.receive()
        assertEquals(null, viewModel.search.first { it == null })
    }

    @Test
    fun search_aFileOperationRefreshesTheResultsWithoutClearingThem() = runTest {
        val home = tempFolder.newFolder("search-home")
        File(home, "Movies/Trip2025").mkdirs()
        File(home, "trip.mp4").writeText("v")
        val deleted = File(home, "Movies/Trip2025/TRIP.txt").apply { writeText("t") }
        val viewModel = browse(TestDirFileRepository(home))
        val shown = CopyOnWriteArrayList<FolderSearch?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.search.collect { shown.add(it) } }
        viewModel.setSearch("trip")
        viewModel.search.first { it != null && it.complete && it.results.size == 3 }
        deleted.delete()
        shown.clear()

        viewModel.reload()
        val refreshed = viewModel.search.first { it != null && it.complete && it.results.size == 2 }

        assertEquals(listOf("trip.mp4", "Trip2025"), refreshed?.results?.map { it.file.name })
        assertEquals(emptyList<FolderSearch?>(), shown.filter { it == null || it.results.size < 2 })
    }
}
