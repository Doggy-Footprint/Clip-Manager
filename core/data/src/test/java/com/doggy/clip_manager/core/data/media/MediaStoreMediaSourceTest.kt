package com.doggy.clip_manager.core.data.media

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MediaQuery
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaStoreMediaSourceTest {

    class MediaRows : ContentProvider() {
        var rows: List<Map<String, Any?>> = emptyList()

        override fun onCreate(): Boolean = true

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?): Cursor {
            val columns = projection.orEmpty()
            return MatrixCursor(columns).apply { rows.forEach { row -> addRow(columns.map { row[it] }) } }
        }

        override fun getType(uri: Uri): String? = null

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null

        override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = 0

        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int = 0
    }

    @Test
    fun query_namesTheArtistOfASoundWhereTheStoreKnowsIt() = runTest {
        val provider = Robolectric.buildContentProvider(MediaRows::class.java)
            .create(ProviderInfo().apply { authority = MediaStore.AUTHORITY })
            .get()
        provider.rows = listOf("Night Bus", MediaStore.UNKNOWN_STRING, null).mapIndexed { index, artist ->
            mapOf(
                MediaStore.MediaColumns._ID to index.toLong(),
                MediaStore.MediaColumns.DISPLAY_NAME to "$index.mp3",
                MediaStore.MediaColumns.DATE_MODIFIED to 1L,
                MediaStore.MediaColumns.SIZE to 1L,
                MediaStore.Audio.AudioColumns.ARTIST to artist,
            )
        }

        val entries = MediaStoreMediaSource(ApplicationProvider.getApplicationContext<Context>()).query(MediaQuery(setOf(MediaKind.AUDIO)))

        assertEquals(listOf("Night Bus", null, null), entries.map { it.artist })
    }

    @Test
    fun query_fillsTheSizeOfEveryEntryAndZeroWhereTheStoreHasNone() = runTest {
        val provider = Robolectric.buildContentProvider(MediaRows::class.java)
            .create(ProviderInfo().apply { authority = MediaStore.AUTHORITY })
            .get()
        provider.rows = listOf(
            mapOf(
                MediaStore.MediaColumns._ID to 1L,
                MediaStore.MediaColumns.DISPLAY_NAME to "long.mp4",
                MediaStore.MediaColumns.DATE_MODIFIED to 20L,
                MediaStore.MediaColumns.SIZE to 5_000_000_000L,
            ),
            mapOf(
                MediaStore.MediaColumns._ID to 2L,
                MediaStore.MediaColumns.DISPLAY_NAME to "pending.mp4",
                MediaStore.MediaColumns.DATE_MODIFIED to 10L,
                MediaStore.MediaColumns.SIZE to null,
            ),
        )

        val entries = MediaStoreMediaSource(ApplicationProvider.getApplicationContext<Context>()).query(MediaQuery(setOf(MediaKind.VIDEO)))

        assertEquals(listOf("long.mp4" to 5_000_000_000L, "pending.mp4" to 0L), entries.map { it.displayName to it.sizeBytes })
    }
}
