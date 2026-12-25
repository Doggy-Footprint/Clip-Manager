package com.doggy.clip_manager.core.database

import android.content.Context
import android.database.Cursor
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider

internal fun newInMemoryDatabase(): ClipDatabase =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), ClipDatabase::class.java)
        .allowMainThreadQueries()
        .build()

internal fun SupportSQLiteDatabase.rows(sql: String): List<List<Any?>> = query(sql).use { cursor ->
    buildList { while (cursor.moveToNext()) add((0 until cursor.columnCount).map(cursor::valueAt)) }
}

private fun Cursor.valueAt(index: Int): Any? = when (getType(index)) {
    Cursor.FIELD_TYPE_NULL -> null
    Cursor.FIELD_TYPE_INTEGER -> getLong(index)
    else -> getString(index)
}

internal data class Column(val name: String, val isNumber: Boolean, val isRowId: Boolean)

internal data class Table(val name: String, val columns: List<Column>) {
    fun has(column: String): Boolean = columns.any { it.name == column }
}

internal fun SupportSQLiteDatabase.appTables(): List<Table> =
    rows("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'")
        .map { it.first() as String }
        .filterNot { it == "android_metadata" || it.startsWith("room_") }
        .map { table ->
            val info = rows("PRAGMA table_info(`$table`)")
                .map { Triple(it[1] as String, (it[2] as String).uppercase().contains("INT"), it[5] as Long) }
            val keys = info.count { (_, _, key) -> key > 0L }
            Table(table, info.map { (name, isNumber, key) -> Column(name, isNumber, isNumber && key > 0L && keys == 1) })
        }

internal fun SupportSQLiteDatabase.seed(table: Table, text: Map<String, String>) {
    val names = table.columns.joinToString { "`${it.name}`" }
    val values = table.columns.map { column ->
        when {
            column.isRowId && table.has("fingerprint") -> null
            column.isNumber -> 1L
            else -> text[column.name] ?: "seed"
        }
    }
    execSQL("INSERT INTO `${table.name}` ($names) VALUES (${values.joinToString { "?" }})", values.toTypedArray<Any?>())
}
