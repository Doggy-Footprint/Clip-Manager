package com.doggy.clip_manager.feature.network.provider

import com.doggy.clip_manager.feature.network.RemoteException
import com.doggy.clip_manager.feature.network.RemoteFailure
import com.doggy.clip_manager.feature.network.RemoteFile
import java.io.Closeable

private const val BLOCK_BYTES = 1024 * 1024

internal class BlockReader(private val file: RemoteFile, blockBytes: Int = BLOCK_BYTES) : Closeable {
    private val block = ByteArray(blockBytes)
    private var blockStart = 0L
    private var blockFilled = 0

    val sizeBytes: Long get() = file.sizeBytes

    fun read(position: Long, into: ByteArray, count: Int): Int {
        val wanted = minOf(count.toLong(), sizeBytes - position).coerceAtLeast(0L).toInt()
        var done = 0
        while (done < wanted) {
            val at = position + done
            if (at !in blockStart until blockStart + blockFilled) fill(at)
            val from = (at - blockStart).toInt()
            val copied = minOf(wanted - done, blockFilled - from)
            block.copyInto(into, done, from, from + copied)
            done += copied
        }
        return done
    }

    override fun close() = file.close()

    private fun fill(at: Long) {
        blockFilled = 0
        val count = minOf(block.size.toLong(), sizeBytes - at).toInt()
        val got = file.read(at, block, count)
        if (got !in 1..count) throw RemoteException(RemoteFailure.CONNECTION_LOST)
        blockStart = at
        blockFilled = got
    }
}
