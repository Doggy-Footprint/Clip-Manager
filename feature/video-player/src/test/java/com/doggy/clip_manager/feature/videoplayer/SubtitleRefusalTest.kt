package com.doggy.clip_manager.feature.videoplayer

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class RefusingSubtitles : ContentProvider() {
    override fun onCreate() = true
    override fun getType(uri: Uri) = "text/plain"
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = throw IllegalStateException("signed out")
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<out String>?) = 0
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SubtitleRefusalTest {
    @Before
    fun register() {
        Robolectric.buildContentProvider(RefusingSubtitles::class.java).create("com.example.cloud.subtitles")
    }

    @Test
    fun aSubtitleWhoseAppIsSignedOut_isReportedAsUnreadable() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val read = context.contentResolver.readSubtitleFile(Uri.parse("content://com.example.cloud.subtitles/movie.srt"))
        assertEquals(SubtitleFileFailure.READ_FAILED, read)
    }
}
