package com.doggy.clip_manager.feature.browser

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestFileRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BrowserViewModelVolumeTest {
    private val viewModels = mutableListOf<BrowserViewModel>()

    @After
    fun finishViewModelsWhileMainIsStillTheTestDispatcher() = runBlocking {
        viewModels.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() }
    }

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var internal: File
    private lateinit var card: StorageVolume
    private lateinit var usb: StorageVolume
    private lateinit var dcim: File
    private lateinit var volumes: MutableStateFlow<List<StorageVolume>>
    private lateinit var repository: TestFileRepository

    @Before
    fun createVolumes() {
        internal = tempFolder.newFolder("emulated-0")
        card = StorageVolume("SD 카드", tempFolder.newFolder("1A2B-3C4D"))
        usb = StorageVolume("USB 드라이브", tempFolder.newFolder("5E6F-7A8B"))
        dcim = File(card.root, "DCIM").apply { mkdir() }
        volumes = MutableStateFlow(listOf(card, usb))
        repository = TestFileRepository(
            rootDir = internal,
            entriesByDir = mapOf(
                internal to listOf(FileEntry(File(internal, "Music"), isDirectory = true, isVideo = false)),
                card.root to listOf(FileEntry(dcim, isDirectory = true, isVideo = false)),
                dcim to listOf(FileEntry(File(dcim, "clip.mp4"), isDirectory = false, isVideo = true)),
            ),
            removableVolumes = volumes,
        )
    }

    private fun TestScope.browse(saved: SavedStateHandle = SavedStateHandle()): BrowserViewModel {
        val viewModel = BrowserViewModel(repository, ArchiveRepository(), InMemoryListingOptionsStore(), TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles, saved).also { viewModels += it }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        return viewModel
    }

    private val BrowserViewModel.state: BrowserUiState.Success get() = uiState.value as BrowserUiState.Success

    @Test
    fun volume_aCardIsARootOfItsOwnWithCrumbsFromItsLabel() = runTest {
        val viewModel = browse()

        viewModel.goTo(Place.Folder(card.root))

        assertEquals(listOf(card, usb), viewModel.state.volumes)
        assertTrue(viewModel.state.isAtRoot)
        assertEquals(listOf("SD 카드"), viewModel.state.crumbs("내장 저장소").map { it.label })
        assertEquals(listOf("DCIM"), viewModel.state.entries.map { it.file.name })

        viewModel.open(FileEntry(dcim, isDirectory = true, isVideo = false))

        assertEquals(listOf("SD 카드", "DCIM"), viewModel.state.crumbs("내장 저장소").map { it.label })
        assertTrue(viewModel.navigateUp())
        assertEquals(card.root, viewModel.state.currentDir)
        assertFalse(viewModel.navigateUp())
        assertEquals(card.root, viewModel.state.currentDir)
    }

    @Test
    fun volume_ejectingTheCardYouAreInReturnsToInternalStorageAndNamesIt() = runTest {
        val viewModel = browse()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.search.collect() }
        viewModel.goTo(Place.Folder(dcim))
        viewModel.setSearch("")
        viewModel.search.first { it != null }

        volumes.value = listOf(usb)

        assertEquals(internal, viewModel.state.currentDir)
        assertEquals(listOf("Music"), viewModel.state.entries.map { it.file.name })
        assertEquals(listOf(usb), viewModel.state.volumes)
        assertEquals(card, viewModel.lostVolume.value)
        viewModel.search.first { it == null }

        viewModel.consumeLostVolume()

        assertNull(viewModel.lostVolume.value)
    }

    @Test
    fun volume_ejectingAnotherVolumeLeavesYouWhereYouAre() = runTest {
        val viewModel = browse()
        viewModel.goTo(Place.Folder(dcim))

        volumes.value = listOf(card)

        assertEquals(dcim, viewModel.state.currentDir)
        assertNull(viewModel.lostVolume.value)
    }

    @Test
    fun volume_unpluggingMarksItsFavoriteFoldersMissingWhileTheirPathStillLingers() = runTest {
        val favorites = TestFileInfoRepository().apply { setFavoriteFolder(dcim.path, favorite = true) }
        val viewModel = BrowserViewModel(repository, ArchiveRepository(), InMemoryListingOptionsStore(), favorites, TestMediaIdentityRepository(), onlyLocalFiles).also { viewModels += it }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.favoriteFolders.collect() }
        viewModel.favoriteFolders.first { it == listOf(FavoriteFolder(dcim, missing = false)) }

        volumes.value = listOf(usb)

        assertTrue(dcim.isDirectory)
        viewModel.favoriteFolders.first { it == listOf(FavoriteFolder(dcim, missing = true)) }
    }

    @Test
    fun volume_goingToAFolderOnAnUnpluggedCardWhileItsPathLingersReportsItMissing() = runTest {
        val viewModel = browse()
        volumes.value = listOf(usb)

        viewModel.goTo(Place.Folder(dcim))

        assertTrue(dcim.isDirectory)
        assertEquals(internal, viewModel.state.currentDir)
        assertEquals(dcim, viewModel.missingFolder.value)
    }

    @Test
    fun volume_restoringIntoAnUnpluggedCardWhileItsPathLingersStartsAtInternalStorage() = runTest {
        val saved = SavedStateHandle()
        browse(saved).goTo(Place.Folder(dcim))
        val afterProcessDeath = SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) })
        volumes.value = listOf(usb)

        val restored = browse(afterProcessDeath)

        assertTrue(dcim.isDirectory)
        assertEquals(internal, restored.state.currentDir)
    }
}
