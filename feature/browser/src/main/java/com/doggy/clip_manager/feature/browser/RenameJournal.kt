package com.doggy.clip_manager.feature.browser

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.util.UUID
import javax.inject.Inject

@Serializable
internal data class RenameStep(val from: String, val to: String, val hides: Boolean = false)

internal class RenameJournal(private val file: File, val steps: List<RenameStep>, started: Int = 0) {
    var started: Int = started
        private set

    fun mark(count: Int): Boolean = try {
        RandomAccessFile(file, "rw").use { it.write(countBytes(count)) }
        started = count
        true
    } catch (e: IOException) {
        Log.w(LOG_TAG, "could not record step $count", e)
        false
    }

    fun discard() {
        file.delete()
    }
}

internal class RenameJournals @Inject constructor(@ApplicationContext private val context: Context) {
    private val folder: File by lazy { File(context.noBackupFilesDir, "feature_browser_renames") }

    fun begin(steps: List<RenameStep>): RenameJournal? = try {
        folder.mkdirs()
        val file = File(folder, UUID.randomUUID().toString())
        RandomAccessFile(file, "rw").use {
            it.write(countBytes(0) + Json.encodeToString(steps).encodeToByteArray())
            it.fd.sync()
        }
        RenameJournal(file, steps)
    } catch (e: IOException) {
        Log.w(LOG_TAG, "could not record a rename", e)
        null
    }

    fun unfinished(): List<RenameJournal> = folder.listFiles().orEmpty().sortedByDescending { it.lastModified() }.mapNotNull(::read)

    private fun read(file: File): RenameJournal? = try {
        val bytes = file.readBytes()
        val steps = Json.decodeFromString<List<RenameStep>>(bytes.decodeToString(startIndex = minOf(Int.SIZE_BYTES, bytes.size)))
        RenameJournal(file, steps, ByteBuffer.wrap(bytes).getInt())
    } catch (e: IOException) {
        Log.w(LOG_TAG, "could not read an unfinished rename", e)
        null
    } catch (e: SerializationException) {
        Log.w(LOG_TAG, "dropped a rename that never started", e)
        file.delete()
        null
    }
}

private const val LOG_TAG = "RenameJournal"

private fun countBytes(count: Int): ByteArray = ByteBuffer.allocate(Int.SIZE_BYTES).putInt(count).array()
