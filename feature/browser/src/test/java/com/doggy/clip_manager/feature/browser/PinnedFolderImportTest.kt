package com.doggy.clip_manager.feature.browser

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PinnedFolderImportTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val infos = TestFileInfoRepository()

    private fun store(folders: String) =
        context.getSharedPreferences("feature_browser_bookmarks", Context.MODE_PRIVATE).edit().putString("folders", folders).commit()

    private suspend fun favorites() = infos.observeFavoriteFolders().first()

    @Test
    fun run_movesTheFoldersPinnedByAnOlderVersionIntoTheFavorites() = runBlocking {
        store("""["/storage/emulated/0/Movies","/storage/emulated/0/odd, \"quoted\" [name]"]""")
        infos.setFavoriteFolder("/storage/emulated/0/Music", favorite = true)

        PinnedFolderImport(context, infos).run()

        assertEquals(setOf("/storage/emulated/0/Music", "/storage/emulated/0/Movies", "/storage/emulated/0/odd, \"quoted\" [name]"), favorites())
    }

    @Test
    fun run_again_doesNotBringBackAFolderTheUserRemoved() = runBlocking {
        store("""["/storage/emulated/0/Movies"]""")
        PinnedFolderImport(context, infos).run()
        infos.setFavoriteFolder("/storage/emulated/0/Movies", favorite = false)

        PinnedFolderImport(context, infos).run()

        assertEquals(emptySet<String>(), favorites())
    }

    @Test
    fun run_withAnUnreadableStore_importsNothing() = runBlocking {
        store("not json")

        PinnedFolderImport(context, infos).run()

        assertEquals(emptySet<String>(), favorites())
    }
}
