package com.doggy.clip_manager.feature.network.smb

import java.io.Closeable
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

internal enum class Ask(val code: Int) {
    NEGOTIATE(0), SIGN_IN(1), SIGN_OUT(2), OPEN_SHARE(3), LEAVE_SHARE(4), OPEN(5), CLOSE(6), READ(8), LIST(14), FACTS(16), OTHER(-1)
}

internal class TestFile(val bytes: ByteArray, val claimedSize: Long = bytes.size.toLong())

internal enum class Signing { HONEST, NONE, WRONG }

internal class SmbTestServer(
    val user: String = "minji",
    val password: String = "made-up-password",
    val share: String = "photos",
    val folders: Map<String, List<String>> = mapOf("" to emptyList()),
    val files: Map<String, TestFile> = emptyMap(),
    val guestsWelcome: Boolean = false,
    val sessionFlags: Int = 0,
    val signing: Signing = Signing.HONEST,
    val silentOn: Ask? = null,
    val garbageOn: Ask? = null,
    val linkEverywhere: Boolean = false,
    val endlessFolder: Boolean = false,
    val announcesEncryptionButAnswersInTheClear: Boolean = false,
    val listingBytes: Int = Int.MAX_VALUE,
    private val listingMillis: Long = 0L,
) : Closeable {
    private val socket = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
    private val connections = CopyOnWriteArrayList<Socket>()
    private val conversations = CopyOnWriteArrayList<Thread>()
    val asked = CopyOnWriteArrayList<Ask>()
    private val silenced = CountDownLatch(1)

    @Volatile
    var silent = false
    val port: Int get() = socket.localPort
    val connectionsMade: Int get() = connections.size

    init {
        thread(isDaemon = true, name = "smb-test-server") { acceptAll() }
    }

    fun pauseBeforeListing() = Thread.sleep(listingMillis)

    fun fellSilent() = silenced.countDown()

    fun awaitSilence(): Boolean = silenced.await(5L, TimeUnit.SECONDS)

    fun everybodyHungUp(): Boolean = conversations.onEach { it.join(5_000L) }.none { it.isAlive }

    fun dropConnections() = connections.forEach { it.close() }

    override fun close() {
        socket.close()
        dropConnections()
    }

    private fun acceptAll() {
        while (true) {
            val client = try {
                socket.accept()
            } catch (e: IOException) {
                return
            }
            connections += client
            conversations += thread(isDaemon = true, name = "smb-test-connection") { serve(client) }
        }
    }

    private fun serve(client: Socket) {
        val conversation = SmbConversation(this)
        try {
            val input = DataInputStream(client.getInputStream())
            while (true) {
                val request = ByteArray(input.readInt()).also(input::readFully)
                val reply = conversation.answer(request) ?: continue
                client.getOutputStream().apply {
                    write(byteArrayOf(0, (reply.size shr 16).toByte(), (reply.size shr 8).toByte(), reply.size.toByte()) + reply)
                    flush()
                }
            }
        } catch (e: EOFException) {
            client.close()
        } catch (e: IOException) {
            client.close()
        }
    }
}
