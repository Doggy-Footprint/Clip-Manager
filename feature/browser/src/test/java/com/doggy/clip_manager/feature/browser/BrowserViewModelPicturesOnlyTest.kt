package com.doggy.clip_manager.feature.browser

import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.operation.ArchiveFailure
import com.doggy.clip_manager.core.data.operation.ArchiveListing
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import java.util.Collections
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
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
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BrowserViewModelPicturesOnlyTest {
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

    @Before
    fun createHome() {
        home = tempFolder.newFolder("pictures-home")
    }

    private fun zipOf(name: String, vararg paths: String): File {
        val target = File(home, name)
        ZipOutputStream(target.outputStream()).use { out ->
            paths.forEach { path ->
                out.putNextEntry(ZipEntry(path))
                if (!path.endsWith("/")) out.write(path.toByteArray())
                out.closeEntry()
            }
        }
        return target
    }

    private class LockedArchives : ArchiveRepository() {
        val pathsListedWithPassword: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

        override suspend fun list(archive: File, path: String, password: CharArray?): ArchiveListing {
            if (password == null) return ArchiveListing(emptyList(), readOnly = true, failureReason = ArchiveFailure.PASSWORD_REQUIRED)
            pathsListedWithPassword += path
            return super.list(archive, path, null)
        }
    }

    private suspend fun TestScope.opened(zip: File, archives: ArchiveRepository = ArchiveRepository(), password: CharArray? = null): ArchiveLocation {
        val viewModel = BrowserViewModel(TestDirFileRepository(home), archives, InMemoryListingOptionsStore(), InMemoryBookmarkStore(), onlyLocalFiles)
            .also { viewModels += it }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        viewModel.openArchive(zip, password)
        val inside = withContext(Dispatchers.Default) {
            withTimeout(5_000) { viewModel.uiState.first { (it as? BrowserUiState.Success)?.archive != null } as BrowserUiState.Success }
        }
        return checkNotNull(inside.archive)
    }

    private suspend fun TestScope.picturesOnly(zip: File): Boolean = opened(zip).picturesOnly

    @Test
    fun openArchive_ofPicturesInFolders_isPicturesOnly() = runTest {
        assertEquals(true, picturesOnly(zipOf("book.zip", "001.png", "002.JPG", "chapter 2/", "chapter 2/003.webp")))
    }

    @Test
    fun openArchive_withAnyOtherFileDeepInside_isNotPicturesOnly() = runTest {
        assertEquals(false, picturesOnly(zipOf("mixed.zip", "001.png", "extras/002.png", "extras/readme.txt")))
    }

    @Test
    fun openArchive_skipsHiddenFilesAndMacMetadataLikeTheComicViewer() = runTest {
        assertEquals(true, picturesOnly(zipOf("mac.zip", "001.png", ".DS_Store", "__MACOSX/._001.png", "__MACOSX/Icon")))
    }

    @Test
    fun openArchive_withOnlyFolders_isNotPicturesOnly() = runTest {
        assertEquals(false, picturesOnly(zipOf("empty.zip", "empty/", "empty/inner/")))
    }

    @Test
    fun openArchive_withAPassword_isNotOfferedAsAComic() = runTest {
        val locked = zipOf("locked.zip", "001.png", "chapter 2/", "chapter 2/002.png")

        assertEquals(false, opened(locked, LockedArchives(), "secret".toCharArray()).picturesOnly)
    }

    @Test
    fun openArchive_withAPassword_readsNoFolderBeyondTheOneShown() = runTest {
        val archives = LockedArchives()
        val locked = zipOf("locked.zip", "001.png", "chapter 2/", "chapter 2/002.png", "chapter 3/", "chapter 3/003.png")

        opened(locked, archives, "secret".toCharArray())

        assertEquals(setOf(""), archives.pathsListedWithPassword.toSet())
    }
}
