package com.doggy.clip_manager.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.doggy.clip_manager.core.database.model.BookmarkEntity
import com.doggy.clip_manager.core.database.model.FavoriteEntity
import com.doggy.clip_manager.core.database.model.FileIdentityEntity
import com.doggy.clip_manager.core.database.model.RecentPlaybackEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MigrationV2ToV3Test {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), ClipDatabase::class.java)

    private val name = "migration-2-3-test"

    private fun migrated(): SupportSQLiteDatabase {
        helper.createDatabase(name, 2).apply {
            execSQL(
                "INSERT INTO file_identity (fingerprint, last_known_path, size, mtime_ms) " +
                    "VALUES ('fpA', '/v/a.ts', 100, 11), ('fpB', '/v/it''s b.ts', 200, 22)",
            )
            execSQL("INSERT INTO favorite (fingerprint, kind) VALUES ('fpA', 'VIDEO'), ('fpGone', 'AUDIO')")
            execSQL(
                "INSERT INTO bookmark (id, fingerprint, kind, position) " +
                    "VALUES (3, 'fpA', 'VIDEO', 5000), (9, 'fpA', 'VIDEO', 1000), (12, 'fpGone', 'AUDIO', 7)",
            )
            execSQL(
                "INSERT INTO recent_playback (path, last_position_ms, played_at_ms) " +
                    "VALUES ('/v/a.ts', 5000, 100), ('/v/never-resolved.ts', 0, 300)",
            )
            close()
        }
        return helper.runMigrationsAndValidate(name, 3, true, MIGRATION_2_3)
    }

    private fun opened(): ClipDatabase {
        migrated().close()
        return Room.databaseBuilder(ApplicationProvider.getApplicationContext<Context>(), ClipDatabase::class.java, name)
            .addMigrations(MIGRATION_3_4)
            .allowMainThreadQueries()
            .build()
    }

    @Test
    fun migrate_keepsIdentitiesFavoritesBookmarksAndRecents() = runTest {
        val db = opened()
        try {
            assertEquals(
                listOf(FileIdentityEntity("/v/a.ts", "fpA", 100, 11), FileIdentityEntity("/v/it's b.ts", "fpB", 200, 22)),
                db.fileIdentityDao().getByPaths(listOf("/v/a.ts", "/v/it's b.ts")).sortedBy { it.fingerprint },
            )
            assertEquals(
                setOf(FavoriteEntity("fpA", "VIDEO"), FavoriteEntity("fpGone", "AUDIO")),
                db.favoriteDao().observeAll().first().toSet(),
            )
            assertEquals(
                setOf(
                    BookmarkEntity(3, "fpA", "VIDEO", 5000, name = null),
                    BookmarkEntity(9, "fpA", "VIDEO", 1000, name = null),
                    BookmarkEntity(12, "fpGone", "AUDIO", 7, name = null),
                ),
                db.bookmarkDao().observeAll().first().toSet(),
            )
            assertEquals(
                listOf(RecentPlaybackEntity("/v/never-resolved.ts", 0, 300, null), RecentPlaybackEntity("/v/a.ts", 5000, 100, "fpA")),
                db.recentPlaybackDao().observeRecent(10).first(),
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun migrate_remembersTheSizeOfEveryIdentifiedContent() {
        assertEquals(
            listOf(listOf<Any?>("fpA", 100L), listOf<Any?>("fpB", 200L)),
            migrated().rows("SELECT fingerprint, size FROM file_content ORDER BY fingerprint"),
        )
    }

    @Test
    fun migrate_newBookmarksDoNotReuseAnExistingId() = runTest {
        val db = opened()
        try {
            val added = db.bookmarkDao().insert(BookmarkEntity(fingerprint = "fpB", kind = "VIDEO", position = 1))
            assertFalse("id=$added", added in setOf(3L, 9L, 12L))
            assertEquals(4, db.bookmarkDao().observeAll().first().size)
        } finally {
            db.close()
        }
    }
}
