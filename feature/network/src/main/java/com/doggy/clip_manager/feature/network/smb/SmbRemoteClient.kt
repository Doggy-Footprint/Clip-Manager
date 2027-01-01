package com.doggy.clip_manager.feature.network.smb

import com.doggy.clip_manager.feature.network.Credentials
import com.doggy.clip_manager.feature.network.MAX_LISTED_ENTRIES
import com.doggy.clip_manager.feature.network.RemoteClient
import com.doggy.clip_manager.feature.network.RemoteEntry
import com.doggy.clip_manager.feature.network.RemoteException
import com.doggy.clip_manager.feature.network.RemoteFailure
import com.doggy.clip_manager.feature.network.RemoteFile
import com.doggy.clip_manager.feature.network.RemoteListing
import com.doggy.clip_manager.feature.network.RemotePath
import com.doggy.clip_manager.feature.network.RemoteServer
import com.doggy.clip_manager.feature.network.isSafeName
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.msfscc.fileinformation.FileIdBothDirectoryInformation
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.share.DiskEntry
import com.hierynomus.smbj.share.DiskShare
import com.hierynomus.smbj.share.File
import java.util.EnumSet

private const val SELF_AND_PARENT = 2

private val reconnecting = setOf(RemoteFailure.CONNECTION_LOST, RemoteFailure.NO_ANSWER)

internal class SmbRemoteClient(
    private val server: RemoteServer,
    private val credentials: () -> Credentials?,
    private val limits: SmbTimeLimits = SmbTimeLimits(),
    private val maxEntries: Int = MAX_LISTED_ENTRIES,
) : RemoteClient {
    private val lock = Any()
    private var connection: SmbConnection? = null

    override fun list(folder: RemotePath): RemoteListing = asking { share ->
        share.openDirectory(folder.onServer(), EnumSet.of(AccessMask.FILE_LIST_DIRECTORY, AccessMask.FILE_READ_ATTRIBUTES), null, SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null)
            .letGo { directory ->
                val answers = directory.iterator(FileIdBothDirectoryInformation::class.java)
                val entries = ArrayList<RemoteEntry>()
                var seen = 0
                while (answers.hasNext() && seen < maxEntries + SELF_AND_PARENT) {
                    seen++
                    answers.next().toEntry()?.let(entries::add)
                }
                RemoteListing(entries, truncated = answers.hasNext())
            }
    }

    override fun entry(path: RemotePath): RemoteEntry = asking { share ->
        share.open(path.onServer(), EnumSet.of(AccessMask.FILE_READ_ATTRIBUTES), null, SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null).letGo { opened ->
            val facts = opened.fileInformation
            RemoteEntry(
                name = path.name,
                isFolder = facts.standardInformation.isDirectory,
                sizeBytes = facts.standardInformation.endOfFile.coerceAtLeast(0L),
                modifiedMillis = facts.basicInformation.lastWriteTime.toEpochMillis(),
            )
        }
    }

    override fun open(path: RemotePath): RemoteFile = asking { share ->
        val file = share.openFile(path.onServer(), EnumSet.of(AccessMask.FILE_READ_DATA, AccessMask.FILE_READ_ATTRIBUTES), null, SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null)
        var opened: RemoteFile? = null
        try {
            val size = file.fileInformation.standardInformation.endOfFile
            if (size < 0L) throw RemoteException(RemoteFailure.REFUSED)
            SmbRemoteFile(file, size).also { opened = it }
        } finally {
            if (opened == null) file.letGo()
        }
    }

    override fun close() = synchronized(lock) { drop() }

    private fun <T> asking(ask: (DiskShare) -> T): T {
        val (share, reused) = shareToAsk()
        return try {
            share.answering { ask(share) }
        } catch (e: RemoteException) {
            if (e.failure !in reconnecting) throw e
            drop(share)
            if (!reused || Thread.currentThread().isInterrupted) throw e
            shareToAsk().first.let { fresh -> fresh.answering { ask(fresh) } }
        }
    }

    private fun shareToAsk(): Pair<DiskShare, Boolean> = synchronized(lock) {
        connection?.let { it.share to true } ?: (connect().share to false)
    }

    private fun connect(): SmbConnection {
        val known = credentials()
        if (known == null && server.user != null) throw RemoteException(RemoteFailure.NO_CREDENTIALS)
        return known.use { SmbConnection.open(server, it, limits) }.also { connection = it }
    }

    private fun drop(share: DiskShare) = synchronized(lock) { if (connection?.share === share) drop() }

    private fun drop() {
        connection?.close()
        connection = null
    }
}

private inline fun <T> DiskShare.answering(ask: () -> T): T = try {
    naming(otherwise = RemoteFailure.REFUSED, block = ask)
} catch (e: RemoteException) {
    throw if (e.failure == RemoteFailure.REFUSED && !isConnected) RemoteException(RemoteFailure.CONNECTION_LOST) else e
}

private class SmbRemoteFile(private val file: File, override val sizeBytes: Long) : RemoteFile {
    override fun read(position: Long, into: ByteArray, count: Int): Int =
        file.diskShare.answering { file.read(into, position, 0, count) }

    override fun close() = file.letGo()
}

private fun RemotePath.onServer(): String = segments.joinToString("\\")

private inline fun <D : DiskEntry, T> D.letGo(use: (D) -> T): T = try {
    use(this)
} finally {
    letGo()
}

private fun DiskEntry.letGo() {
    try {
        closeNoWait()
    } catch (e: RuntimeException) {
        return
    }
}

private fun FileIdBothDirectoryInformation.toEntry(): RemoteEntry? {
    if (!isSafeName(fileName)) return null
    val isFolder = has(FileAttributes.FILE_ATTRIBUTE_DIRECTORY)
    return RemoteEntry(
        name = fileName,
        isFolder = isFolder,
        sizeBytes = if (isFolder) 0L else endOfFile.coerceAtLeast(0L),
        modifiedMillis = lastWriteTime.toEpochMillis(),
        hidden = has(FileAttributes.FILE_ATTRIBUTE_HIDDEN) || fileName.startsWith("."),
    )
}

private fun FileIdBothDirectoryInformation.has(attribute: FileAttributes): Boolean = fileAttributes and attribute.value != 0L
