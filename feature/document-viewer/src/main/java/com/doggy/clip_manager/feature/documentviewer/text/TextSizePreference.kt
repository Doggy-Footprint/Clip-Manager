package com.doggy.clip_manager.feature.documentviewer.text

import android.content.Context

internal const val MIN_TEXT_SP = 10
internal const val MAX_TEXT_SP = 32
internal const val DEFAULT_TEXT_SP = 14
internal const val TEXT_SP_STEP = 2

internal class TextSizePreference(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var sizeSp: Int
        get() = prefs.getInt(KEY, DEFAULT_TEXT_SP).coerceIn(MIN_TEXT_SP, MAX_TEXT_SP)
        set(value) {
            prefs.edit().putInt(KEY, value.coerceIn(MIN_TEXT_SP, MAX_TEXT_SP)).apply()
        }

    private companion object {
        const val PREFS = "feature_document_viewer"
        const val KEY = "text_size_sp"
    }
}
