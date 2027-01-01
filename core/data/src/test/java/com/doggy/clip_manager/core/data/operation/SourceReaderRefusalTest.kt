package com.doggy.clip_manager.core.data.operation

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class RefusingFiles : ContentProvider() {
    companion object {
        const val AUTHORITY = "com.example.cloud.files"
        var failure: RuntimeException = IllegalStateException("signed out")
    }

    override fun onCreate() = true
    override fun getType(uri: Uri) = "text/plain"
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = throw failure
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<out String>?) = 0
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SourceReaderRefusalTest {
    private val reader = SourceReader(ApplicationProvider.getApplicationContext<Context>(), ArchiveRepository())
    private val source = FileOperationSource.Content("content://${RefusingFiles.AUTHORITY}/note", "note.txt")

    @Before
    fun register() {
        Robolectric.buildContentProvider(RefusingFiles::class.java).create(RefusingFiles.AUTHORITY)
    }

    @Test
    fun aRefusalOfAnyKind_reachesTheCallerAsAnIOException() = runTest {
        for (refusal in listOf(IllegalStateException("x"), UnsupportedOperationException("x"), IllegalArgumentException("x"), SecurityException("x"))) {
            RefusingFiles.failure = refusal
            for (read in listOf<suspend () -> Any>({ reader.localFile(source) }, { reader.readText(source) })) {
                val error = runCatching { read() }.exceptionOrNull()
                assertTrue("$refusal arrived as $error", error is IOException)
            }
        }
    }
}
