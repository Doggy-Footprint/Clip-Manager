package com.doggy.clip_manager.feature.backup

import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import android.util.MalformedJsonException
import kotlinx.serialization.json.Json
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.io.StringReader

private const val FORMAT = "clip-manager-backup"
private const val VERSION = 1
private const val FORMAT_FIELD = "format"
private const val VERSION_FIELD = "version"
private const val CREATED_AT_FIELD = "createdAt"
private const val METADATA_FIELD = "metadata"
private const val SETTINGS_FIELD = "settings"
private const val PARTS_FIELD = "parts"
private const val MISSING_PARTS_FIELD = "missingParts"

internal sealed interface ReadBackup {
    class Readable(val backup: Backup, val counts: Map<Holding, Int>) : ReadBackup

    data class Refused(val why: Refusal) : ReadBackup
}

internal object BackupJson {
    private val settingsJson = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    fun write(backup: Backup, output: OutputStream) = JsonWriter(output.bufferedWriter()).use { json ->
        json.beginObject()
        json.name(FORMAT_FIELD).value(FORMAT)
        json.name(VERSION_FIELD).value(VERSION)
        json.name(CREATED_AT_FIELD).value(backup.createdAtMillis)
        json.name(METADATA_FIELD).value(backup.metadata)
        json.name(SETTINGS_FIELD).value(settingsJson.encodeToString(backup.settings))
        json.name(PARTS_FIELD).beginObject()
        backup.parts.forEach { (id, content) -> json.name(id).value(content) }
        json.endObject()
        json.name(MISSING_PARTS_FIELD).beginArray()
        backup.missingParts.forEach(json::value)
        json.endArray()
        json.endObject()
        Unit
    }

    fun read(input: InputStream): ReadBackup {
        var whenBroken = Refusal.FOREIGN
        return try {
            JsonReader(input.bufferedReader()).use { json ->
                json.beginObject()
                if (json.nextName() != FORMAT_FIELD || json.nextString() != FORMAT) return ReadBackup.Refused(Refusal.FOREIGN)
                whenBroken = Refusal.DAMAGED
                require(json.nextName() == VERSION_FIELD)
                val version = json.nextInt()
                require(version >= 1)
                if (version > VERSION) return ReadBackup.Refused(Refusal.NEWER)
                val backup = json.readContents()
                ReadBackup.Readable(backup, countsIn(backup.metadata))
            }
        } catch (_: EOFException) {
            ReadBackup.Refused(Refusal.DAMAGED)
        } catch (_: MalformedJsonException) {
            ReadBackup.Refused(whenBroken)
        } catch (_: IllegalStateException) {
            ReadBackup.Refused(whenBroken)
        } catch (_: IllegalArgumentException) {
            ReadBackup.Refused(whenBroken)
        }
    }

    private fun JsonReader.readContents(): Backup {
        var createdAtMillis: Long? = null
        var metadata: String? = null
        var settings: SavedSettings? = null
        var parts: Map<String, String>? = null
        var missingParts: List<String>? = null
        while (hasNext()) {
            when (nextName()) {
                CREATED_AT_FIELD -> createdAtMillis = nextLong()
                METADATA_FIELD -> metadata = nextString()
                SETTINGS_FIELD -> settings = settingsJson.decodeFromString<SavedSettings>(nextString())
                PARTS_FIELD -> parts = readParts()
                MISSING_PARTS_FIELD -> missingParts = readStrings()
                else -> skipValue()
            }
        }
        endObject()
        require(peek() == JsonToken.END_DOCUMENT)
        return Backup(
            createdAtMillis = requireNotNull(createdAtMillis),
            metadata = requireNotNull(metadata),
            settings = requireNotNull(settings),
            parts = requireNotNull(parts),
            missingParts = requireNotNull(missingParts),
        )
    }

    private fun JsonReader.readParts(): Map<String, String> = buildMap {
        beginObject()
        while (hasNext()) put(nextName(), nextString())
        endObject()
    }

    private fun JsonReader.readStrings(): List<String> = buildList {
        beginArray()
        while (hasNext()) add(nextString())
        endArray()
    }

    private fun countsIn(metadata: String): Map<Holding, Int> = JsonReader(StringReader(metadata)).use { json ->
        val lengths = buildMap {
            json.beginObject()
            while (json.hasNext()) {
                val name = json.nextName()
                if (json.peek() == JsonToken.BEGIN_ARRAY) put(name, json.skipArray()) else json.skipValue()
            }
            json.endObject()
        }
        Holding.entries.associateWith { lengths[it.listName] ?: 0 }.filterValues { it > 0 }
    }

    private fun JsonReader.skipArray(): Int {
        var length = 0
        beginArray()
        while (hasNext()) {
            skipValue()
            length++
        }
        endArray()
        return length
    }
}
