package com.doggy.clip_manager.core.data

import android.util.JsonReader
import android.util.JsonToken
import java.io.StringReader

internal fun nestsDeeperThan(levels: Int, json: String): Boolean = JsonReader(StringReader(json)).use { reader ->
    var depth = 0
    while (depth <= levels) {
        when (reader.peek()) {
            JsonToken.BEGIN_ARRAY -> reader.beginArray().also { depth++ }
            JsonToken.BEGIN_OBJECT -> reader.beginObject().also { depth++ }
            JsonToken.END_ARRAY -> reader.endArray().also { depth-- }
            JsonToken.END_OBJECT -> reader.endObject().also { depth-- }
            JsonToken.NAME -> reader.nextName()
            JsonToken.END_DOCUMENT -> return false
            else -> reader.skipValue()
        }
    }
    true
}
