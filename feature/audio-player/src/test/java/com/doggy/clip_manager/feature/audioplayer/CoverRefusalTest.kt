package com.doggy.clip_manager.feature.audioplayer

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.util.awaitRunningMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class RefusingPictures : ContentProvider() {
    companion object {
        const val AUTHORITY = "com.example.cloud.pictures"
    }

    override fun onCreate() = true
    override fun getType(uri: Uri) = "image/png"
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = throw IllegalStateException("signed out")
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<out String>?) = 0
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CoverRefusalTest {
    private val bed = AudioTestBed()
    private var crash: Throwable? = null
    private val earlier = Thread.currentThread().uncaughtExceptionHandler

    @Before
    fun listen() {
        Robolectric.buildContentProvider(RefusingPictures::class.java).create(RefusingPictures.AUTHORITY)
        Thread.currentThread().setUncaughtExceptionHandler { _, e -> crash = e }
    }

    @After
    fun end() {
        Thread.currentThread().uncaughtExceptionHandler = earlier
    }

    @Test
    fun aCoverWhoseAppIsSignedOut_failsWithoutACrash() {
        bed.covers.choose("fp", FileOperationSource.Content("content://${RefusingPictures.AUTHORITY}/1", "cover.png"))
        awaitRunningMain(5_000) { crash != null || bed.covers.change.value == CoverChange.FAILED }
        assertEquals("the app crashed", null, crash)
    }
}
