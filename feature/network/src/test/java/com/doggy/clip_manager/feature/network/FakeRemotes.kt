package com.doggy.clip_manager.feature.network

import com.doggy.clip_manager.feature.network.provider.BlockReader
import java.io.File
import java.io.InputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlin.concurrent.withLock

internal class KeysInMemory(var key: SecretKey? = null) : SecretKeys {
    override fun existing(): SecretKey? = key

    override fun create(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey().also { key = it }
}

internal fun storeIn(folder: File, keys: SecretKeys = KeysInMemory()) = ServerStore(File(folder, "servers"), SecretBox(keys))

internal fun nasServer(id: String = "nas-id", name: String = "거실 NAS", user: String? = "minji") =
    RemoteServer(id, name, host = "192.0.2.10", share = "photos", user = user)

internal class EndlessFile(private val eagerBytes: Long) : RemoteFile {
    val rest = CountDownLatch(1)

    @Volatile
    var closed = false

    override val sizeBytes = Long.MAX_VALUE

    override fun read(position: Long, into: ByteArray, count: Int): Int {
        if (position >= eagerBytes && !rest.await(10L, TimeUnit.SECONDS)) throw RemoteException(RemoteFailure.NO_ANSWER)
        return count
    }

    override fun close() {
        closed = true
    }
}

internal class RemoteStream(file: RemoteFile) : InputStream() {
    private val reader = BlockReader(file)
    private var position = 0L

    override fun read(): Int = ByteArray(1).let { if (read(it, 0, 1) < 0) -1 else it[0].toInt() and 0xFF }

    override fun read(into: ByteArray, offset: Int, count: Int): Int {
        val part = ByteArray(count)
        val got = reader.read(position, part, count)
        part.copyInto(into, offset, 0, got)
        position += got
        return if (got == 0) -1 else got
    }

    override fun close() = reader.close()
}

internal class FakeFile(private val bytes: ByteArray, override val sizeBytes: Long, private val failAt: Long) : RemoteFile {
    val reads = CopyOnWriteArrayList<Pair<Long, Int>>()

    @Volatile
    var closed = false

    override fun read(position: Long, into: ByteArray, count: Int): Int {
        reads += position to count
        if (position >= failAt) throw RemoteException(RemoteFailure.NO_ANSWER)
        if (position >= bytes.size) return -1
        val end = minOf(position + count, bytes.size.toLong(), failAt).toInt()
        bytes.copyInto(into, 0, position.toInt(), end)
        return end - position.toInt()
    }

    override fun close() {
        closed = true
    }
}

internal class FakeRemoteClient : RemoteClient {
    val folders = HashMap<RemotePath, RemoteListing>()
    val contents = HashMap<RemotePath, ByteArray>()
    val claimedSizes = HashMap<RemotePath, Long>()
    val openedFiles = CopyOnWriteArrayList<FakeFile>()
    val listed = CopyOnWriteArrayList<RemotePath>()
    var failure: RemoteFailure? = null
    var failReadsAt = Long.MAX_VALUE
    val endless = HashMap<RemotePath, EndlessFile>()
    val answering = ReentrantLock()

    @Volatile
    var closedOn: Thread? = null

    fun put(path: RemotePath, bytes: ByteArray, claimedSize: Long = bytes.size.toLong()) {
        contents[path] = bytes
        claimedSizes[path] = claimedSize
    }

    override fun list(folder: RemotePath): RemoteListing {
        listed += folder
        answering.withLock { failure?.let { throw RemoteException(it) } }
        return folders[folder] ?: throw RemoteException(RemoteFailure.NOT_FOUND)
    }

    override fun entry(path: RemotePath): RemoteEntry {
        failure?.let { throw RemoteException(it) }
        return RemoteEntry(path.name, isFolder = false, sizeBytes = claimedSizes[path] ?: throw RemoteException(RemoteFailure.NOT_FOUND), modifiedMillis = 1_000L)
    }

    override fun open(path: RemotePath): RemoteFile {
        failure?.let { throw RemoteException(it) }
        endless[path]?.let { return it }
        val bytes = contents[path] ?: throw RemoteException(RemoteFailure.NOT_FOUND)
        return FakeFile(bytes, claimedSizes.getValue(path), failReadsAt).also { openedFiles += it }
    }

    override fun close() {
        closedOn = Thread.currentThread()
    }
}
