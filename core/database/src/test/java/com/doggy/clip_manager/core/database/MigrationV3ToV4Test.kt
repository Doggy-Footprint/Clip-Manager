package com.doggy.clip_manager.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MigrationV3ToV4Test {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), ClipDatabase::class.java)

    @Test
    fun migrate_keepsFavoritesAndAddsAnEmptyListOfArchiveEntries() {
        val name = "migration-3-4-test"
        helper.createDatabase(name, 3).apply {
            execSQL("INSERT INTO file_identity (path, fingerprint, size, mtime_ms) VALUES ('/v/work.zip', 'fpWork', 100, 11)")
            execSQL("INSERT INTO favorite (fingerprint, kind) VALUES ('archive-entry:00000001:5', 'AUDIO')")
            close()
        }

        val db = helper.runMigrationsAndValidate(name, 4, true, MIGRATION_3_4)

        assertEquals(listOf(listOf<Any?>("archive-entry:00000001:5", "AUDIO")), db.rows("SELECT fingerprint, kind FROM favorite"))
        assertEquals(listOf(listOf<Any?>("/v/work.zip", "fpWork")), db.rows("SELECT path, fingerprint FROM file_identity"))
        assertEquals(emptyList<List<Any?>>(), db.rows("SELECT * FROM archive_entry"))
    }
}
