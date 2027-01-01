package com.doggy.clip_manager.core.data.operation

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorOutputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream

internal enum class TarCompression { NONE, GZIP, XZ }

internal class TarFormatHandler(private val compression: TarCompression) : ArchiveFormatHandler {
    private fun input(archive: File, job: Job): InputStream {
        val base = BufferedInputStream(FileInputStream(archive).stoppedBy(job))
        return when (compression) {
            TarCompression.NONE -> base
            TarCompression.GZIP -> GzipPartsStream(base)
            TarCompression.XZ -> XZCompressorInputStream(base, true, lzmaMemoryLimitKb())
        }
    }

    private fun output(target: File): OutputStream {
        val base = BufferedOutputStream(FileOutputStream(target))
        return when (compression) {
            TarCompression.NONE -> base
            TarCompression.GZIP -> GzipCompressorOutputStream(base)
            TarCompression.XZ -> XZCompressorOutputStream(base)
        }
    }

    override suspend fun readEntries(archive: File, password: CharArray?): List<RawArchiveEntry> = readListing(archive, password).entries

    override suspend fun readListing(archive: File, password: CharArray?): RawListing = try {
        val input = input(archive, currentCoroutineContext().job)
        TarWalker(BufferedInputStream(input)).use { tar ->
            val entries = TarListing().apply { generateSequence(tar::next).forEach(::add) }.entries()
            RawListing(entries, holdsMore = tar.holdsMoreThanZeros() || input is GzipPartsStream && input.holdsMore)
        }
    } catch (e: ArchiveException) {
        throw e
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw ArchiveException(ArchiveFailure.CORRUPT)
    }

    override fun isEncrypted(archive: File): Boolean = false

    override fun reader(archive: File, password: CharArray?): ArchiveEntryReader = TarEntryReader { TarWalker(input(archive, NonCancellable)) }

    override suspend fun write(target: File, entries: List<WritableArchiveEntry>) {
        TarArchiveOutputStream(output(target)).use { tar ->
            tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_GNU)
            tar.setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
            val pathOfContent = HashMap<Int, String>()
            for (entry in entries.inReadingOrder()) {
                if (!tar.putOriginal(entry, pathOfContent)) tar.putNew(entry)
                tar.closeArchiveEntry()
            }
            tar.finish()
        }
    }
}

private val WritableArchiveEntry.isHardLink: Boolean
    get() = origin?.entry?.let { it.symlinkTarget == null && it.tarPlace != null && it.tarPlace.content != it.tarPlace.header } ?: false

private data class ReadingTurn(val copy: Int, val position: Int)

private fun List<WritableArchiveEntry>.inReadingOrder(): List<WritableArchiveEntry> {
    val headers = mapNotNullTo(HashSet()) { it.origin?.entry?.tarPlace?.header }
    val contents = HashSet<Int>()
    val copies = HashMap<Int, Int>()
    fun turnOf(entry: WritableArchiveEntry): ReadingTurn {
        val place = entry.origin?.entry?.tarPlace ?: return ReadingTurn(Int.MAX_VALUE, 0)
        val orphaned = place.content?.takeIf { entry.isHardLink && it !in headers && contents.add(it) }
        return ReadingTurn(copies.merge(place.header, 1, Int::plus) ?: 1, orphaned ?: place.header)
    }
    return map { turnOf(it) to it }.sortedWith(compareBy({ it.first.copy }, { it.first.position })).map { it.second }
}

private suspend fun TarArchiveOutputStream.putNew(entry: WritableArchiveEntry) = when (entry) {
    is WritableArchiveEntry.Folder -> putArchiveEntry(TarArchiveEntry(entry.path.trimEnd('/') + "/"))
    is WritableArchiveEntry.Data -> {
        putArchiveEntry(TarArchiveEntry(entry.path).apply { size = entry.size })
        entry.writeTo(this)
    }
}

private suspend fun TarArchiveOutputStream.putOriginal(entry: WritableArchiveEntry, pathOfContent: MutableMap<Int, String>): Boolean {
    val place = entry.origin?.entry?.tarPlace ?: return false
    val reader = entry.origin?.reader as? TarEntryReader ?: return false
    val linkedPath = if (entry.isHardLink) pathOfContent[place.content] else null
    val position = if (entry.isHardLink && linkedPath == null) place.content ?: place.header else place.header
    val header = reader.headerAt(position)
    if (header.isSparse) throw ArchiveException(ArchiveFailure.SPARSE_FILE)
    header.name = if (header.isDirectory) "${entry.path}/" else entry.path
    linkedPath?.let { header.linkName = it }
    putArchiveEntry(header)
    if (!header.isLink && !header.isDirectory) {
        reader.contentAt(position).use { it.pumpTo(this, TransferMeter()) }
        pathOfContent[position] = entry.path
    }
    return true
}

private class TarEntryReader(private val reopen: () -> TarWalker) : ArchiveEntryReader {
    private var tar = reopen()
    private var position = -1
    private var unread: TarArchiveEntry? = null

    override fun open(entry: RawArchiveEntry): InputStream = contentAt(entry.tarPlace?.content ?: throw ArchiveException(ArchiveFailure.BROKEN_LINK))

    override fun storedCrc(entry: RawArchiveEntry): Long? = null

    override fun close() = tar.close()

    fun headerAt(wanted: Int): TarArchiveEntry {
        if (wanted < position || wanted == position && unread == null) {
            tar.close()
            tar = reopen()
            position = -1
        }
        while (position < wanted) {
            unread = tar.next()
            position++
        }
        return unread ?: throw ArchiveException(ArchiveFailure.CORRUPT)
    }

    fun contentAt(wanted: Int): InputStream {
        headerAt(wanted)
        unread = null
        return tar.content()
    }
}
