package com.doggy.clip_manager.feature.browser

import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.operation.ArchiveListing
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BrowserViewModelArchiveOpeningTest {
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
    private lateinit var music: File
    private lateinit var pack: File

    @Before
    fun createFolders() {
        home = tempFolder.newFolder("opening-home")
        music = File(home, "Music").apply { mkdir() }
        pack = File(home, "pack.zip")
        ZipOutputStream(pack.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("inside.txt"))
            zip.write("x".toByteArray())
            zip.closeEntry()
        }
    }

    private class HeldArchives : ArchiveRepository() {
        val listingMayFinish = CompletableDeferred<Unit>()

        override suspend fun list(archive: File, path: String, password: CharArray?): ArchiveListing {
            listingMayFinish.await()
            return super.list(archive, path, password)
        }
    }

    private val archives = HeldArchives()

    private fun TestScope.browse(): BrowserViewModel {
        val viewModel = BrowserViewModel(TestDirFileRepository(home), archives, InMemoryListingOptionsStore(), TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles).also { viewModels += it }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        return viewModel
    }

    private suspend fun BrowserViewModel.enteredArchiveWithin(millis: Long): BrowserUiState.Success? =
        withContext(Dispatchers.Default) {
            withTimeoutOrNull(millis) { uiState.first { (it as? BrowserUiState.Success)?.archive != null } as BrowserUiState.Success }
        }

    @Test
    fun openArchive_movingOnBeforeItListsLeavesTheUserWhereTheyWent() = runTest {
        val viewModel = browse()

        viewModel.openArchive(pack)
        viewModel.open(FileEntry(music, isDirectory = true, isVideo = false))
        archives.listingMayFinish.complete(Unit)

        assertNull(viewModel.enteredArchiveWithin(2_000))
        assertEquals(music, (viewModel.uiState.value as BrowserUiState.Success).currentDir)
    }

    @Test
    fun openArchive_cancellingItStaysInTheFolder() = runTest {
        val viewModel = browse()

        viewModel.openArchive(pack)
        viewModel.cancelArchiveOpening()
        archives.listingMayFinish.complete(Unit)

        assertNull(viewModel.enteredArchiveWithin(2_000))
        assertNull(viewModel.openingArchive.value)
    }

    @Test
    fun openArchive_dropsTheOpeningNoticeOnceInside() = runTest {
        val viewModel = browse()

        viewModel.openArchive(pack)
        archives.listingMayFinish.complete(Unit)

        assertEquals(pack, viewModel.enteredArchiveWithin(5_000)?.archive?.archive)
        assertNull(viewModel.openingArchive.value)
    }
}
