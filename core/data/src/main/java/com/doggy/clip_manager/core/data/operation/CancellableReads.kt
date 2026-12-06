package com.doggy.clip_manager.core.data.operation

import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import java.io.FilterInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel

internal fun InputStream.stoppedBy(job: Job): InputStream = object : FilterInputStream(this) {
    override fun read(): Int {
        job.ensureActive()
        return super.read()
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        job.ensureActive()
        return super.read(b, off, len)
    }

    override fun skip(n: Long): Long {
        job.ensureActive()
        return super.skip(n)
    }
}

internal fun SeekableByteChannel.stoppedBy(job: Job): SeekableByteChannel = object : SeekableByteChannel by this {
    override fun read(dst: ByteBuffer): Int {
        job.ensureActive()
        return this@stoppedBy.read(dst)
    }
}
