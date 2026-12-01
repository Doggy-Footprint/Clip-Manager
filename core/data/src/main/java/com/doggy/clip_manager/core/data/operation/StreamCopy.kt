package com.doggy.clip_manager.core.data.operation

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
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

internal suspend fun transferFile(target: File, meter: TransferMeter, open: () -> InputStream) {
    meter.startFile(target.name)
    val partial = File(target.absoluteFile.parentFile, ".${UUID.randomUUID()}$PARTIAL_SUFFIX")
    try {
        open().use { input -> partial.outputStream().use { input.pumpTo(it, meter) } }
        if (!partial.renameTo(target)) Files.move(partial.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
    } finally {
        partial.delete()
    }
    meter.finishFile()
}

internal fun crc32Of(input: InputStream): Long {
    val crc = CRC32()
    val buffer = ByteArray(COPY_BUFFER_BYTES)
    while (true) {
        val read = input.read(buffer)
        if (read < 0) return crc.value
        crc.update(buffer, 0, read)
    }
}
