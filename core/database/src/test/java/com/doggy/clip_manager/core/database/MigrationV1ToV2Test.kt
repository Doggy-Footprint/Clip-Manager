package com.doggy.clip_manager.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * V6 (F7, C10, Q3): v1 -> v2 through MigrationTestHelper with the exported schemas.
 * New-table usability is checked column-agnostically (PRAGMA table_info) because column names are
 * not specified; the v1 columns come from the committed schemas/.../1.json.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MigrationV1ToV2Test {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), ClipDatabase::class.java)

    private val name = "migration-test"

    private val v1Rows = listOf(
        Triple("/a.ts", 5_000L, 100L),
        Triple("/b.ts", 0L, 300L),
        Triple("/c d.ts", 123_456L, 200L),
    )

    private fun recentRows(db: SupportSQLiteDatabase): List<Triple<String, Long, Long>> =
        db.query("SELECT path, last_position_ms, played_at_ms FROM recent_playback ORDER BY path").use { c ->
            buildList { while (c.moveToNext()) add(Triple(c.getString(0), c.getLong(1), c.getLong(2))) }
        }

    private fun migrated(): SupportSQLiteDatabase {
        helper.createDatabase(name, 1).apply {
            v1Rows.forEach { (p, pos, at) ->
                execSQL("INSERT INTO recent_playback (path, last_position_ms, played_at_ms) VALUES ('$p', $pos, $at)")
            }
            close()
        }
        return helper.runMigrationsAndValidate(name, 2, true, MIGRATION_1_2)
    }

    @Test
    fun migrate_V6_C10_Q3_recentPlaybackRowsPreservedExactly() {
        val db = migrated()

        assertEquals(v1Rows.size, recentRows(db).size)
        assertEquals(v1Rows.sortedBy { it.first }, recentRows(db))
    }

    @Test
    fun migrate_V6_F7_newTablesExistAndAcceptInsertAndSelect() {
        val db = migrated()

        for (table in listOf("file_identity", "favorite", "bookmark")) {
            val columns = mutableListOf<Triple<String, String, Int>>()
            db.query("PRAGMA table_info($table)").use { c ->
                while (c.moveToNext()) columns += Triple(c.getString(1), c.getString(2).uppercase(), c.getInt(5))
            }
            assertTrue("table $table must exist", columns.isNotEmpty())
            val insertable = columns.filterNot { (_, type, pk) -> pk > 0 && type.contains("INT") }
            val names = insertable.joinToString(",") { "`${it.first}`" }
            val values = insertable.joinToString(",") { (_, type, _) -> if (type.contains("INT")) "7" else "'v'" }
            db.execSQL("INSERT INTO `$table` ($names) VALUES ($values)")
            db.query("SELECT COUNT(*) FROM `$table`").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("table $table", 1, c.getInt(0))
            }
        }
        assertEquals(v1Rows.size, recentRows(db).size)
    }
}
