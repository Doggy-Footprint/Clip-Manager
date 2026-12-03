package com.doggy.clip_manager.feature.browser

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BookmarkStoreTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun load_X17_withNothingSaved_isEmpty() {
        assertEquals(emptyList<File>(), SharedPreferencesBookmarkStore(context).load())
    }

    @Test
    fun save_X17_thenLoadFromANewStore_keepsTheFoldersInOrder() {
        val folders = listOf(
            File("/storage/emulated/0/Movies"),
            File("/storage/emulated/0/DCIM/Camera"),
            File("/storage/emulated/0/odd, \"quoted\" [name]"),
        )

        SharedPreferencesBookmarkStore(context).save(folders)

        assertEquals(folders, SharedPreferencesBookmarkStore(context).load())
    }
}
