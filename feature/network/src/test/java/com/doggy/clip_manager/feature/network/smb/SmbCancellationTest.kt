package com.doggy.clip_manager.feature.network.smb

import com.doggy.clip_manager.feature.network.Credentials
import com.doggy.clip_manager.feature.network.RemoteException
import com.doggy.clip_manager.feature.network.RemoteFailure
import com.doggy.clip_manager.feature.network.RemotePath
import com.doggy.clip_manager.feature.network.RemoteServer
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.nio.channels.SocketChannel
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private const val SOON_MILLIS = 2_000L
private val patiently = SmbTimeLimits(connectMillis = 30_000, requestMillis = 30_000L, readMillis = 30_000L)

class SmbCancellationTest {
    private val opened = ArrayList<AutoCloseable>()
    private val picture = checkNotNull(RemotePath.of(listOf("beach.jpg")))

    @After
    fun closeEverything() = opened.asReversed().forEach { it.close() }

    private fun silentOn(step: Ask) = SmbTestServer(
        folders = mapOf("" to listOf("beach.jpg")),
        files = mapOf("beach.jpg" to TestFile(ByteArray(3_000))),
        silentOn = step,
    ).also { opened += it }

    private fun clientOf(server: SmbTestServer) = clientOf(server.port, server.user, server.password)

    private fun clientOf(port: Int, user: String = "minji", password: String = "made-up") =
        SmbRemoteClient(RemoteServer("id", "NAS", "127.0.0.1", "photos", user, port), { Credentials(user, password.toCharArray()) }, patiently)
            .also { opened += it }

    private fun listing(client: SmbRemoteClient): Thread = thread(isDaemon = true) {
        try {
            client.list(RemotePath.ROOT)
        } catch (e: InterruptedException) {
            return@thread
        } catch (e: RemoteException) {
            return@thread
        }
    }

    private fun assertEndsSoon(step: String, asking: Thread) {
        asking.join(SOON_MILLIS)
        assertFalse("$step still waits", asking.isAlive)
    }

    @Test
    fun `a cancelled connect returns at once and hangs up`() {
        listOf(Ask.NEGOTIATE, Ask.SIGN_IN, Ask.OPEN_SHARE).forEach { step ->
            val server = silentOn(step)
            val asking = listing(clientOf(server))
            assertTrue(server.awaitSilence())

            asking.interrupt()

            assertEndsSoon(step.name, asking)
            assertTrue("$step left the connection open", server.everybodyHungUp())
        }
    }

    @Test
    fun `a cancelled connect to an address that does not answer returns at once`() {
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { full ->
            opened += List(20) {
                SocketChannel.open().apply {
                    configureBlocking(false)
                    connect(full.localSocketAddress)
                }
            }
            val asking = listing(clientOf(full.localPort))
            asking.join(500L)
            assertTrue("the address answered", asking.isAlive)

            asking.interrupt()

            assertEndsSoon("connect", asking)
        }
    }

    @Test
    fun `closing does not wait for a connect that gets no answer`() {
        val server = silentOn(Ask.NEGOTIATE)
        val client = clientOf(server)
        val asking = listing(client)
        assertTrue(server.awaitSilence())

        assertEndsSoon("close", thread(isDaemon = true) { client.close() })

        assertEndsSoon("connect", asking)
        assertTrue(server.everybodyHungUp())
    }

    @Test
    fun `a cancelled listing leaves the connection to the file that is being read`() {
        val server = silentOn(Ask.LIST)
        val client = clientOf(server)
        val file = client.open(picture)
        val asking = listing(client)
        assertTrue(server.awaitSilence())

        asking.interrupt()

        assertEndsSoon("list", asking)
        assertEquals(100, file.read(0L, ByteArray(100), 100))
        assertEquals(1, server.connectionsMade)
    }

    @Test
    fun `a closed client does not connect again`() {
        val server = silentOn(Ask.LIST)
        val client = clientOf(server)
        client.close()

        assertEquals(RemoteFailure.CONNECTION_LOST, assertThrows(RemoteException::class.java) { client.open(picture) }.failure)
        assertEquals(0, server.connectionsMade)
    }

    @Test
    fun `a socket that comes after the end is not connected`() {
        ServerSocket(0).use { listening ->
            val sockets = AbortableSockets(connectMillis = 1_000)
            sockets.abort()

            assertThrows(SocketException::class.java) { sockets.createSocket("127.0.0.1", listening.localPort) }
        }
    }
}
