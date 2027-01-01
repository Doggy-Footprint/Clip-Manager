package com.doggy.clip_manager.feature.cleanup

import com.doggy.clip_manager.core.data.ContentFingerprint
import com.doggy.clip_manager.core.data.repository.StoredFileRepository
import com.doggy.clip_manager.core.model.StoredFile
import com.doggy.clip_manager.core.model.StoredFileOrder
import com.doggy.clip_manager.core.model.StoredFileQuery
import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private const val COMPARE_BUFFER_BYTES = 128 * 1024

internal sealed interface ScanEvent {
    data class Progress(val fraction: Float) : ScanEvent

    data class Found(val copies: List<FileCopy>) : ScanEvent

    data object Unreadable : ScanEvent
}

internal open class DuplicateScanner @Inject constructor(private val storedFiles: StoredFileRepository) {
    private val buffers = ByteArray(COMPARE_BUFFER_BYTES) to ByteArray(COMPARE_BUFFER_BYTES)

    suspend fun scan(minBytes: Long, onEvent: (ScanEvent) -> Unit): Result<Unit> =
        storedFiles.find(StoredFileQuery(StoredFileOrder.LARGEST, minBytes = maxOf(minBytes, 1L))).map { compare(it, onEvent) }

    protected open fun read(file: File): InputStream = file.inputStream()

    private suspend fun compare(files: List<StoredFile>, onEvent: (ScanEvent) -> Unit) {
        val sameSizes = files.distinctBy { it.file.pathIgnoringCase }.groupBy { it.sizeBytes }.values.filter { it.size > 1 }
        val meter = ScanMeter(sameSizes.sumOf { it.listedBytes() }, onEvent)
        for (sameSize in sameSizes) {
            meter.start(sameSize.listedBytes())
            val separate = sameSize.mapNotNull { FileCopy.of(it.file) }.filter { it.sizeBytes > 0 }.distinctBy { it.identity }
            for (alike in alikeByFingerprint(separate, onEvent)) {
                identicalIn(alike, meter, onEvent).forEach { onEvent(ScanEvent.Found(it)) }
            }
            meter.finish()
        }
    }

    private suspend fun alikeByFingerprint(copies: List<FileCopy>, onEvent: (ScanEvent) -> Unit): List<List<FileCopy>> {
        val byFingerprint = LinkedHashMap<String, MutableList<FileCopy>>()
        for (copy in copies.groupBy { it.sizeBytes }.values.filter { it.size > 1 }.flatten()) {
            currentCoroutineContext().ensureActive()
            try {
                byFingerprint.getOrPut(ContentFingerprint.of(copy.sizeBytes) { read(copy.file) }) { mutableListOf() } += copy
            } catch (_: IOException) {
                onEvent(ScanEvent.Unreadable)
            }
        }
        return byFingerprint.values.filter { it.size > 1 }
    }

    private suspend fun identicalIn(alike: List<FileCopy>, meter: ScanMeter, onEvent: (ScanEvent) -> Unit): List<List<FileCopy>> {
        var readable = alike
        while (true) {
            try {
                return groupIdentical(readable, meter)
            } catch (e: UnreadableCopy) {
                onEvent(ScanEvent.Unreadable)
                readable = readable - e.copy
            }
        }
    }

    private suspend fun groupIdentical(copies: List<FileCopy>, meter: ScanMeter): List<List<FileCopy>> {
        val groups = mutableListOf<MutableList<FileCopy>>()
        for (copy in copies) {
            val group = groups.firstOrNull { haveSameBytes(it.first(), copy, meter) }
            if (group != null) group += copy else groups += mutableListOf(copy)
        }
        return groups.filter { it.size > 1 }
    }

    private suspend fun haveSameBytes(first: FileCopy, second: FileCopy, meter: ScanMeter): Boolean {
        val same = CopyReader(first, ::read).use { left -> CopyReader(second, ::read).use { right -> haveSameBytes(left, right, meter) } }
        listOf(first, second).forEach { if (!it.isUnchanged(FileCopy.of(it.file))) throw UnreadableCopy(it) }
        return same
    }

    private suspend fun haveSameBytes(left: CopyReader, right: CopyReader, meter: ScanMeter): Boolean {
        val (leftBuffer, rightBuffer) = buffers
        while (!left.isDone) {
            currentCoroutineContext().ensureActive()
            val read = left.fill(leftBuffer)
            right.fill(rightBuffer)
            if (!leftBuffer.contentEquals(rightBuffer)) return false
            meter.advance(read)
        }
        return true
    }
}

private fun List<StoredFile>.listedBytes(): Long = sumOf { it.sizeBytes }

private class UnreadableCopy(val copy: FileCopy, cause: IOException? = null) : Exception(cause)

private class CopyReader(private val copy: FileCopy, open: (File) -> InputStream) : Closeable {
    private val input = reading { open(copy.file) }
    private var remaining = copy.sizeBytes
    val isDone: Boolean get() = remaining == 0L

    fun fill(buffer: ByteArray): Int = reading {
        val wanted = minOf(buffer.size.toLong(), remaining).toInt()
        var filled = 0
        while (filled < wanted) {
            val read = input.read(buffer, filled, wanted - filled)
            if (read < 0) throw EOFException("${copy.file.name} is shorter than it was")
            filled += read
        }
        buffer.fill(0, fromIndex = wanted)
        remaining -= wanted
        wanted
    }

    override fun close() = input.close()

    private inline fun <T> reading(read: () -> T): T = try {
        read()
    } catch (e: IOException) {
        throw UnreadableCopy(copy, e)
    }
}

private class ScanMeter(private val totalBytes: Long, private val onEvent: (ScanEvent) -> Unit) {
    private var finishedBytes = 0L
    private var underWayBytes = 0L
    private var comparedBytes = 0L

    fun start(bytes: Long) {
        underWayBytes = bytes
        comparedBytes = 0L
    }

    fun advance(bytes: Int) {
        comparedBytes = minOf(comparedBytes + bytes, underWayBytes)
        report()
    }

    fun finish() {
        comparedBytes = underWayBytes
        report()
        finishedBytes += underWayBytes
    }

    private fun report() = onEvent(ScanEvent.Progress((finishedBytes + comparedBytes).toFloat() / totalBytes))
}
