package com.doggy.clip_manager.feature.cbzreader

import android.content.Context
import android.content.SharedPreferences
import com.doggy.clip_manager.core.model.FileOperationSource
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

internal val FileOperationSource.bookKey: String
    get() = when (this) {
        is FileOperationSource.Local -> file.absolutePath
        is FileOperationSource.Content -> uri
        is FileOperationSource.Archived -> "${archive.absolutePath}!/$path"
    }

@Singleton
internal class CbzReadingStore(private val prefs: SharedPreferences, private val capacity: Int) {

    @Inject
    constructor(@ApplicationContext context: Context) : this(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE), CAPACITY)

    fun lastPage(book: String): Int? = prefs.getInt(PAGE + book, -1).takeIf { it >= 0 }

    fun savePage(book: String, page: Int) {
        val used = prefs.all.mapNotNull { (key, value) ->
            if (key.startsWith(USED) && value is Long) key.removePrefix(USED) to value else null
        }.toMap()
        val evicted = (used - book).entries.sortedBy { it.value }.map { it.key }.dropLast(capacity - 1)
        val editor = prefs.edit()
        evicted.forEach { editor.remove(PAGE + it).remove(USED + it) }
        editor.putInt(PAGE + book, page).putLong(USED + book, (used.values.maxOrNull() ?: 0L) + 1).apply()
    }

    var direction: CbzDirection
        get() = prefs.getString(DIRECTION, null).let { name -> CbzDirection.entries.firstOrNull { it.name == name } } ?: CbzDirection.LeftToRight
        set(value) = prefs.edit().putString(DIRECTION, value.name).apply()

    companion object {
        const val CAPACITY = 200
        private const val DIRECTION = "direction"
        private const val PREFS = "feature_cbz_reader"
        private const val PAGE = "page:"
        private const val USED = "used:"
    }
}
