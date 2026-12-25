package com.doggy.clip_manager.core.data.metadata

import android.content.Context
import android.database.Cursor
import android.os.CancellationSignal
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.SupportSQLiteQuery
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.database.ClipDatabase
import java.util.concurrent.atomic.AtomicInteger

internal class QueryCounter {
    private val seen = AtomicInteger()

    val database: ClipDatabase = Room
        .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), ClipDatabase::class.java)
        .allowMainThreadQueries()
        .openHelperFactory { configuration -> CountingHelper(FrameworkSQLiteOpenHelperFactory().create(configuration)) }
        .build()

    suspend fun during(block: suspend () -> Unit): Int {
        val before = seen.get()
        block()
        return seen.get() - before
    }

    private fun count(query: SupportSQLiteQuery) {
        if ("room_table_modification_log" !in query.sql) seen.incrementAndGet()
    }

    private inner class CountingHelper(private val helper: SupportSQLiteOpenHelper) : SupportSQLiteOpenHelper by helper {
        override val writableDatabase: SupportSQLiteDatabase get() = CountingDatabase(helper.writableDatabase)
        override val readableDatabase: SupportSQLiteDatabase get() = CountingDatabase(helper.readableDatabase)
    }

    private inner class CountingDatabase(private val opened: SupportSQLiteDatabase) : SupportSQLiteDatabase by opened {
        override fun query(query: SupportSQLiteQuery): Cursor = opened.query(query).also { count(query) }

        override fun query(query: SupportSQLiteQuery, cancellationSignal: CancellationSignal?): Cursor =
            opened.query(query, cancellationSignal).also { count(query) }
    }
}
