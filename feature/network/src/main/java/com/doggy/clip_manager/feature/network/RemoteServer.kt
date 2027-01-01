package com.doggy.clip_manager.feature.network

import java.io.Closeable

internal const val SMB_PORT = 445

internal data class RemoteServer(
    val id: String,
    val name: String,
    val host: String,
    val share: String,
    val user: String?,
    val port: Int = SMB_PORT,
) {
    override fun toString(): String = "RemoteServer($id)"
}

internal class Credentials(val user: String, val password: CharArray) : Closeable {
    override fun close() = password.fill('\u0000')
}
