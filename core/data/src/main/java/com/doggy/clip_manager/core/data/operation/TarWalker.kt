package com.doggy.clip_manager.core.data.operation

import org.apache.commons.compress.MemoryLimitException
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarConstants
import java.io.Closeable
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream

private const val MAX_HEADER_BYTES = 256L * 1024
private const val MAX_NESTED_HEADERS = 32
private const val SPARSE_READ_BYTES = 256
private const val SKIP_BUFFER_BYTES = 8 * 1024

internal class TarWalker(input: InputStream) : Closeable {
    private val source = HeaderLimitedStream(input)
    private val tar = ShallowTarStream(source)
    private val skipped = ByteArray(SKIP_BUFFER_BYTES)

    fun next(): TarArchiveEntry? = try {
        if (tar.currentEntry != null) content().use { rest -> while (rest.read(skipped) >= 0) Unit }
        source.limitedToAHeader { tar.nextEntry }
    } catch (e: MemoryLimitException) {
        throw ArchiveException(ArchiveFailure.NOT_ENOUGH_MEMORY)
    }

    fun content(): InputStream {
        val mostAtOnce = if (tar.currentEntry.isSparse) SPARSE_READ_BYTES else Int.MAX_VALUE
        return object : FilterInputStream(tar) {
            override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, minOf(len, mostAtOnce))

            override fun close() = Unit
        }
    }

    fun holdsMoreThanZeros(): Boolean = try {
        source.holdsMoreThanZeros()
    } catch (e: IOException) {
        true
    }

    override fun close() = tar.close()
}

private class ShallowTarStream(input: InputStream) : TarArchiveInputStream(input, TarConstants.DEFAULT_RCDSIZE) {
    private var nestedHeaders = 0

    override fun getNextEntry(): TarArchiveEntry? {
        if (nestedHeaders == MAX_NESTED_HEADERS) throw ArchiveException(ArchiveFailure.CORRUPT)
        nestedHeaders++
        return try {
            super.getNextEntry()
        } finally {
            nestedHeaders--
        }
    }
}

private class HeaderLimitedStream(input: InputStream) : FilterInputStream(input) {
    private var left = Long.MAX_VALUE

    fun <T> limitedToAHeader(read: () -> T): T {
        left = MAX_HEADER_BYTES
        return try {
            read()
        } finally {
            left = Long.MAX_VALUE
        }
    }

    override fun read(): Int = super.read().also { if (it >= 0) spend(1) }

    override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) spend(it) }

    private fun spend(bytes: Int) {
        left -= bytes
        if (left < 0) throw ArchiveException(ArchiveFailure.CORRUPT)
    }
}
