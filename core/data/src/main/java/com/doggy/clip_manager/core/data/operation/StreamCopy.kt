package com.doggy.clip_manager.core.data.operation

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.CRC32

internal suspend fun InputStream.pumpTo(output: OutputStream, meter: TransferMeter) {
    val context = currentCoroutineContext()
    val buffer = ByteArray(COPY_BUFFER_BYTES)
    while (true) {
        context.ensureActive()
        val read = read(buffer)
        if (read < 0) return
        output.write(buffer, 0, read)
        meter.advance(read.toLong())
    }
}

internal suspend fun transferFile(target: File, meter: TransferMeter, modifiedMillis: Long? = null, open: () -> InputStream) {
    meter.startFile(target.name)
    open().use { input -> target.outputStream().use { input.pumpTo(it, meter) } }
    modifiedMillis?.let(target::keepModified)
    meter.finishFile()
}

internal fun File.keepModified(millis: Long) {
    if (millis > 0L) setLastModified(millis)
}

internal fun InputStream.drain() {
    val buffer = ByteArray(COPY_BUFFER_BYTES)
    while (read(buffer) >= 0) Unit
}

internal fun InputStream.readAtMost(limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(COPY_BUFFER_BYTES)
    while (true) {
        val read = read(buffer)
        if (read < 0) return out.toByteArray()
        if (read > limit - out.size()) throw ArchiveException(ArchiveFailure.TOO_LARGE)
        out.write(buffer, 0, read)
    }
}

internal suspend fun crc32Of(input: InputStream): Long {
    val context = currentCoroutineContext()
    val crc = CRC32()
    val buffer = ByteArray(COPY_BUFFER_BYTES)
    while (true) {
        context.ensureActive()
        val read = input.read(buffer)
        if (read < 0) return crc.value
        crc.update(buffer, 0, read)
    }
}
