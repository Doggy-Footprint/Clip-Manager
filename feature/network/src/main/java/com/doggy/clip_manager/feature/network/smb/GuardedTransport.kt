package com.doggy.clip_manager.feature.network.smb

import com.hierynomus.mserref.NtStatus
import com.hierynomus.mssmb2.SMB2PacketData
import com.hierynomus.protocol.transport.PacketFactory
import com.hierynomus.protocol.transport.PacketHandlers
import com.hierynomus.protocol.transport.PacketReceiver
import com.hierynomus.protocol.transport.TransportException
import com.hierynomus.protocol.transport.TransportLayer
import com.hierynomus.smb.SMBPacket
import com.hierynomus.smb.SMBPacketData
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.transport.TransportLayerFactory
import com.hierynomus.smbj.transport.tcp.direct.DirectTcpTransportFactory
import java.io.IOException

private const val MAX_LINKS_IN_A_ROW = 40

internal class GuardedTransport : TransportLayerFactory<SMBPacketData<*>, SMBPacket<*, *>> {
    private val tcp = DirectTcpTransportFactory<SMBPacketData<*>, SMBPacket<*, *>>()

    @Volatile
    private var line: TransportLayer<SMBPacket<*, *>>? = null

    fun hangUp() {
        try {
            line?.disconnect()
        } catch (e: IOException) {
            return
        }
    }

    override fun createTransportLayer(
        handlers: PacketHandlers<SMBPacketData<*>, SMBPacket<*, *>>,
        config: SmbConfig,
    ): TransportLayer<SMBPacket<*, *>> =
        tcp.createTransportLayer(
            PacketHandlers(handlers.serializer, GuardedReceiver(handlers.receiver), GuardedFactory(handlers.packetFactory)),
            config,
        ).also { line = it }
}

private class GuardedFactory(private val packets: PacketFactory<SMBPacketData<*>>) : PacketFactory<SMBPacketData<*>> by packets {
    override fun read(data: ByteArray): SMBPacketData<*> = refusingBadPackets { packets.read(data) }
}

private class GuardedReceiver(private val receiver: PacketReceiver<SMBPacketData<*>>) : PacketReceiver<SMBPacketData<*>> by receiver {
    private var linksInARow = 0

    override fun handle(packet: SMBPacketData<*>) {
        linksInARow = if (packet.isLink()) linksInARow + 1 else 0
        if (linksInARow > MAX_LINKS_IN_A_ROW) throw TransportException("too many links")
        refusingBadPackets { receiver.handle(packet) }
    }

    private fun SMBPacketData<*>.isLink(): Boolean =
        this is SMB2PacketData && header.statusCode == NtStatus.STATUS_STOPPED_ON_SYMLINK.value
}

private inline fun <T> refusingBadPackets(block: () -> T): T = try {
    block()
} catch (e: RuntimeException) {
    throw TransportException("bad packet")
}
