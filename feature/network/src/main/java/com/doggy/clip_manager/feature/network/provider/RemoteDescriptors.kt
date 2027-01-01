package com.doggy.clip_manager.feature.network.provider

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.ProxyFileDescriptorCallback
import android.os.storage.StorageManager
import android.system.ErrnoException
import android.system.OsConstants
import androidx.annotation.RequiresApi
import java.io.IOException
import java.io.OutputStream
import kotlin.concurrent.thread

private const val PIPE_BYTES = 64 * 1024

internal fun descriptorOf(context: Context, reader: BlockReader): ParcelFileDescriptor =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) seekableDescriptorOf(context, reader) else pipeOf(reader)

@RequiresApi(Build.VERSION_CODES.O)
private fun seekableDescriptorOf(context: Context, reader: BlockReader): ParcelFileDescriptor {
    val worker = HandlerThread("remote-file").apply { start() }
    val served = RemoteFileCallback(reader, onReleased = worker::quitSafely)
    val storage = context.getSystemService(StorageManager::class.java)
    return try {
        storage.openProxyFileDescriptor(ParcelFileDescriptor.MODE_READ_ONLY, served, Handler(worker.looper))
    } catch (e: IOException) {
        served.onRelease()
        throw e
    }
}

@RequiresApi(Build.VERSION_CODES.O)
internal class RemoteFileCallback(private val reader: BlockReader, private val onReleased: () -> Unit) : ProxyFileDescriptorCallback() {
    override fun onGetSize(): Long = reader.sizeBytes

    override fun onRead(offset: Long, size: Int, data: ByteArray): Int = try {
        reader.read(offset, data, size)
    } catch (e: IOException) {
        throw ErrnoException("read", OsConstants.EIO)
    }

    override fun onRelease() {
        reader.close()
        onReleased()
    }
}

internal fun pipeOf(reader: BlockReader): ParcelFileDescriptor {
    val (readEnd, writeEnd) = ParcelFileDescriptor.createReliablePipe()
    thread(name = "remote-file") { reader.use { it.sendThrough(writeEnd) } }
    return readEnd
}

private fun BlockReader.sendThrough(pipe: ParcelFileDescriptor) {
    try {
        ParcelFileDescriptor.AutoCloseOutputStream(pipe.dup()).use(::writeTo)
        pipe.close()
    } catch (e: IOException) {
        pipe.closeWithError("the remote file ended early")
    }
}

internal fun BlockReader.writeTo(output: OutputStream) {
    val buffer = ByteArray(PIPE_BYTES)
    var position = 0L
    while (position < sizeBytes) {
        val count = read(position, buffer, buffer.size)
        output.write(buffer, 0, count)
        position += count
    }
}
