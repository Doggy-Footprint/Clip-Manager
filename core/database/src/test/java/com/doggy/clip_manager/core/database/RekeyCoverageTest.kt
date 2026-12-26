package com.doggy.clip_manager.core.database

import com.doggy.clip_manager.core.database.model.FileIdentityEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RekeyCoverageTest {
    private lateinit var db: ClipDatabase

    @Before
    fun setUp() {
        db = newInMemoryDatabase()
    }

    @After
    fun tearDown() = db.close()

    private val sql get() = db.openHelper.writableDatabase

    private fun tablesWith(column: String): List<Table> {
        val (keyed, others) = sql.appTables().partition { it.has(column) }
        assertTrue("the schema must have tables with a $column column", keyed.isNotEmpty())
        others.filterNot { it.has("fingerprint") }.forEach { sql.seed(it, emptyMap()) }
        return keyed
    }

    private fun valuesOf(table: Table, column: String): Set<Any?> =
        sql.rows("SELECT $column FROM `${table.name}`").mapTo(mutableSetOf()) { it.single() }

    @Test
    fun changedContent_movesTheRowsOfEveryTableWithAFingerprintColumn() = runTest {
        val tables = tablesWith("fingerprint")
        for (table in tables) for (fingerprint in listOf("old", "bystander")) {
            sql.seed(table, mapOf("fingerprint" to fingerprint, "path" to "/$fingerprint.mp4"))
        }

        db.metadataTransactionDao().record(listOf(FileIdentityEntity("/old.mp4", "new", 2, 2))) { false }

        assertEquals(
            tables.associate { it.name to setOf<Any?>("new", "bystander") },
            tables.associate { it.name to valuesOf(it, "fingerprint") },
        )
    }

    @Test
    fun movedFolder_movesTheRowsOfEveryTableWithAPathColumn() = runTest {
        val tables = tablesWith("path")
        for (table in tables) for (path in listOf("/from/clip.mp4", "/bystander/clip.mp4")) {
            sql.seed(table, mapOf("path" to path, "fingerprint" to "content of $path"))
        }

        db.metadataTransactionDao().movePaths("/from", "/to")

        assertEquals(
            tables.associate { it.name to setOf<Any?>("/to/clip.mp4", "/bystander/clip.mp4") },
            tables.associate { it.name to valuesOf(it, "path") },
        )
    }
}
