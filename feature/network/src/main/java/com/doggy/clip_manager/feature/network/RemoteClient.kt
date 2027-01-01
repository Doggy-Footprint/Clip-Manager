package com.doggy.clip_manager.feature.network

import java.io.Closeable
import java.io.IOException

internal const val MAX_LISTED_ENTRIES = 20_000

internal data class RemoteEntry(
    val name: String,
    val isFolder: Boolean,
    val sizeBytes: Long = 0L,
    val modifiedMillis: Long? = null,
    val hidden: Boolean = false,
)

internal data class RemoteListing(val entries: List<RemoteEntry>, val truncated: Boolean = false)

internal interface RemoteFile : Closeable {
    val sizeBytes: Long

    fun read(position: Long, into: ByteArray, count: Int): Int
}

internal interface RemoteClient : Closeable {
    fun list(folder: RemotePath): RemoteListing

    fun entry(path: RemotePath): RemoteEntry

    fun open(path: RemotePath): RemoteFile
}

internal enum class RemoteFailure {
    UNKNOWN_HOST,
    UNREACHABLE,
    NO_ANSWER,
    NOT_SMB,
    LOGIN_REFUSED,
    GUEST_INSTEAD,
    GUEST_REFUSED,
    NO_CREDENTIALS,
    NO_SUCH_SHARE,
    ACCESS_DENIED,
    NOT_FOUND,
    IN_USE,
    CONNECTION_LOST,
    NOT_TAPPED,
    REFUSED,
}

internal class RemoteException(val failure: RemoteFailure) : IOException(failure.name)
