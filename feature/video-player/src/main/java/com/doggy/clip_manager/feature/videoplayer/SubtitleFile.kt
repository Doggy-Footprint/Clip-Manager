package com.doggy.clip_manager.feature.videoplayer

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

internal sealed interface SubtitleFile {
    data class Loaded(val uri: String, val subtitles: List<ExternalSubtitles>) : SubtitleFile
}

internal enum class SubtitleFileFailure : SubtitleFile { UNSUPPORTED, TOO_LARGE, NO_CUES, READ_FAILED }

internal fun ContentResolver.readSubtitleFile(uri: Uri): SubtitleFile {
    try {
        val name = displayName(uri)
        if (SubtitleFormat.of(name) == null) return SubtitleFileFailure.UNSUPPORTED
        val bytes = (openInputStream(uri) ?: throw FileNotFoundException("$uri")).use { it.readAtMost(MAX_SUBTITLE_BYTES + 1) }
        if (bytes.size > MAX_SUBTITLE_BYTES) return SubtitleFileFailure.TOO_LARGE
        val subtitles = parseSubtitleFile(name, bytes, source = "$uri")
        return if (subtitles.isEmpty()) SubtitleFileFailure.NO_CUES else SubtitleFile.Loaded("$uri", subtitles)
    } catch (_: IOException) {
        return SubtitleFileFailure.READ_FAILED
    } catch (_: SecurityException) {
        return SubtitleFileFailure.READ_FAILED
    }
}

private fun ContentResolver.displayName(uri: Uri): String =
    query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        ?: uri.lastPathSegment.orEmpty()

private fun InputStream.readAtMost(limit: Long): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (out.size() < limit) {
        val read = read(buffer, 0, minOf(buffer.size.toLong(), limit - out.size()).toInt())
        if (read < 0) break
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}
