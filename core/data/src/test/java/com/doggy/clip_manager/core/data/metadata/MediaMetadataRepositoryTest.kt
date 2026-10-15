package com.doggy.clip_manager.core.data.metadata

import com.doggy.clip_manager.core.data.repository.OfflineMediaMetadataRepository
import com.doggy.clip_manager.core.database.ClipDatabase
import com.doggy.clip_manager.core.model.MediaKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** V9 (F8 state transitions) and the copyTo contract behind V16/F18 (C23). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaMetadataRepositoryTest {
    private lateinit var db: ClipDatabase
    private lateinit var repo: OfflineMediaMetadataRepository

    @Before
    fun setUp() {
        db = newInMemoryDatabase()
        repo = db.metadataRepository()
    }

    @After
    fun tearDown() = db.close()

    private suspend fun positions(fp: String) = repo.observeBookmarks(fp).first().map { it.position }

    // ---- V9 ----

    @Test
    fun favorite_V9_off_on_off_returnsToOriginalState() = runTest {
        assertFalse(repo.observeFavorite("fp").first())
        repo.toggleFavorite("fp", MediaKind.VIDEO)
        assertTrue(repo.observeFavorite("fp").first())
        repo.toggleFavorite("fp", MediaKind.VIDEO)
        assertFalse(repo.observeFavorite("fp").first())
    }

    @Test
    fun favorite_V9_toggleDoesNotAffectOtherFingerprintAndAllFavoritesListsOnlyOn() = runTest {
        repo.toggleFavorite("fpA", MediaKind.VIDEO)
        repo.toggleFavorite("fpB", MediaKind.VIDEO)
        repo.toggleFavorite("fpB", MediaKind.VIDEO)

        assertTrue(repo.observeFavorite("fpA").first())
        assertFalse(repo.observeFavorite("fpB").first())
        assertEquals(listOf("fpA"), repo.observeAllFavorites().first().map { it.fingerprint })
    }

    @Test
    fun bookmarks_V9_addThreeObservedAscendingThenRemoveByIdThenAllBookmarks() = runTest {
        val id3 = repo.addBookmark("fp", MediaKind.VIDEO, 3_000)
        val id1 = repo.addBookmark("fp", MediaKind.VIDEO, 1_000)
        val id2 = repo.addBookmark("fp", MediaKind.VIDEO, 2_000)
        repo.addBookmark("other", MediaKind.VIDEO, 500)
        assertEquals(3, setOf(id1, id2, id3).size)

        assertEquals(listOf(1_000L, 2_000L, 3_000L), positions("fp"))
        assertEquals(listOf(500L), positions("other"))
        assertEquals(4, repo.observeAllBookmarks().first().size)

        repo.removeBookmark(id2)

        assertEquals(listOf(1_000L, 3_000L), positions("fp"))
        assertEquals(listOf(500L), positions("other"))
        assertEquals(3, repo.observeAllBookmarks().first().size)
    }

    // ---- copyTo contract (F18 / C23) ----

    @Test
    fun copyTo_V16_C23_favoriteCopiedAndOnlyMappedBookmarksAddedSourceKept() = runTest {
        repo.toggleFavorite("src", MediaKind.VIDEO)
        repo.addBookmark("src", MediaKind.VIDEO, 1_000)
        repo.addBookmark("src", MediaKind.VIDEO, 15_000)

        repo.copyTo("src", "dst") { p -> if (p < 10_000) p else null }

        assertTrue(repo.observeFavorite("dst").first())
        assertEquals(listOf(1_000L), positions("dst"))
        assertTrue(repo.observeFavorite("src").first())
        assertEquals(listOf(1_000L, 15_000L), positions("src"))
    }

    @Test
    fun copyTo_V16_mappedValueIsWhatGetsStored() = runTest {
        repo.addBookmark("src", MediaKind.VIDEO, 2_000)
        repo.addBookmark("src", MediaKind.VIDEO, 4_000)

        repo.copyTo("src", "dst") { p -> p / 2 + 7 }

        assertEquals(listOf(1_007L, 2_007L), positions("dst"))
    }

    @Test
    fun copyTo_V16_favoriteIsOrNotOverwrite() = runTest {
        repo.toggleFavorite("dst", MediaKind.VIDEO)
        repo.addBookmark("src", MediaKind.VIDEO, 100)

        repo.copyTo("src", "dst") { it }

        assertTrue("source not favorite must not clear target favorite", repo.observeFavorite("dst").first())
        assertFalse(repo.observeFavorite("src").first())
        assertEquals(listOf(100L), positions("dst"))
        assertNotEquals(emptyList<Long>(), positions("src"))
    }

    @Test
    fun copyTo_V16_allPositionsMappedToNullAddsNoBookmarks() = runTest {
        repo.addBookmark("src", MediaKind.VIDEO, 100)

        repo.copyTo("src", "dst") { null }

        assertEquals(emptyList<Long>(), positions("dst"))
        assertEquals(listOf(100L), positions("src"))
    }
}
