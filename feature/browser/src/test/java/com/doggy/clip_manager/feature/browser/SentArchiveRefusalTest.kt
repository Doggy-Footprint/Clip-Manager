package com.doggy.clip_manager.feature.browser

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.util.awaitRunningMain
import kotlinx.coroutines.cancel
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

class RefusingArchives : ContentProvider() {
    companion object {
        const val AUTHORITY = "com.example.cloud.refusing"
        var failure: RuntimeException = IllegalStateException("signed out")
    }

    override fun onCreate() = true
    override fun getType(uri: Uri) = "application/zip"
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = throw failure
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<out String>?) = 0
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SentArchiveRefusalTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private var crash: Throwable? = null
    private var made: BrowserViewModel? = null
    private val earlier = Thread.currentThread().uncaughtExceptionHandler
    private val source = FileOperationSource.Content("content://${RefusingArchives.AUTHORITY}/photos", "photos.zip")

    @Before
    fun listen() {
        Robolectric.buildContentProvider(RefusingArchives::class.java).create(RefusingArchives.AUTHORITY)
        Thread.currentThread().setUncaughtExceptionHandler { _, e -> crash = e }
    }

    @After
    fun stop() {
        made?.viewModelScope?.cancel()
        Thread.currentThread().uncaughtExceptionHandler = earlier
    }

    private fun browser(saved: SavedStateHandle = SavedStateHandle()): BrowserViewModel {
        val archives = ArchiveRepository()
        return BrowserViewModel(
            TestDirFileRepository(temp.root), archives, InMemoryListingOptionsStore(), TestFileInfoRepository(),
            TestMediaIdentityRepository(), LocalFiles(SourceReader(context, archives)::localFile), saved,
        ).also { made = it }
    }

    private fun assertRefusalIsShown(viewModel: BrowserViewModel) {
        awaitRunningMain(10_000) { crash != null || viewModel.archiveError.value != null }
        assertEquals("the app crashed", null, crash)
    }

    @Test
    fun aSentZipWhoseAppIsSignedOut_showsAnError() {
        RefusingArchives.failure = IllegalStateException("signed out")
        val viewModel = browser()
        viewModel.openReceived(source)
        assertRefusalIsShown(viewModel)
    }

    @Test
    fun aSentZipWhoseAppOpensNoFiles_showsAnError() {
        RefusingArchives.failure = UnsupportedOperationException("no openFile")
        val viewModel = browser()
        viewModel.openReceived(source)
        assertRefusalIsShown(viewModel)
    }

    @Test
    fun aSentZipRefusedAfterTheProcessDied_showsAnError() {
        RefusingArchives.failure = IllegalStateException("signed out")
        val saved = SavedStateHandle(
            mapOf("browser.dir" to temp.root.path, "browser.receivedUri" to source.uri, "browser.receivedName" to source.name),
        )
        assertRefusalIsShown(browser(saved))
    }
}
