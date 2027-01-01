package com.doggy.clip_manager.feature.network.smb

import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketAddress
import javax.net.SocketFactory

internal class AbortableSockets(private val connectMillis: Int) : SocketFactory() {
    private var current: Socket? = null
    private var aborted = false

    fun abort() {
        try {
            synchronized(this) {
                aborted = true
                current
            }?.close()
        } catch (e: IOException) {
            return
        }
    }

    override fun createSocket(): Socket = Socket().also { socket ->
        val late = synchronized(this) {
            current = socket
            aborted
        }
        if (late) socket.close()
    }

    override fun createSocket(host: String, port: Int): Socket = connected(InetSocketAddress(host, port))

    override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
        connected(InetSocketAddress(host, port), InetSocketAddress(localHost, localPort))

    override fun createSocket(host: InetAddress, port: Int): Socket = connected(InetSocketAddress(host, port))

    override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
        connected(InetSocketAddress(address, port), InetSocketAddress(localAddress, localPort))

    private fun connected(remote: SocketAddress, local: SocketAddress? = null): Socket = createSocket().apply {
        local?.let(::bind)
        connect(remote, connectMillis)
    }
}
