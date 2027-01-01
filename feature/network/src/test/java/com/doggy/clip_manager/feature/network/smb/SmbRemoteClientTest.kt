package com.doggy.clip_manager.feature.network.smb

import com.doggy.clip_manager.feature.network.Credentials
import com.doggy.clip_manager.feature.network.RemoteEntry
import com.doggy.clip_manager.feature.network.RemoteException
import com.doggy.clip_manager.feature.network.RemoteFailure
import com.doggy.clip_manager.feature.network.RemotePath
import com.doggy.clip_manager.feature.network.RemoteServer
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private val quickly = SmbTimeLimits(requestMillis = 700L)
private val briefly = SmbTimeLimits(requestMillis = 2_000L)
private val silentReads = SmbTimeLimits(readMillis = 700L)

class SmbRemoteClientTest {
    private val opened = ArrayList<AutoCloseable>()
    private val crashes = CopyOnWriteArrayList<Throwable>()
    private val previousHandler = Thread.getDefaultUncaughtExceptionHandler()

    @Before
    fun recordCrashesOfBackgroundThreads() = Thread.setDefaultUncaughtExceptionHandler { _, error -> crashes += error }

    @After
    fun closeEverything() {
        opened.asReversed().forEach { it.close() }
        Thread.setDefaultUncaughtExceptionHandler(previousHandler)
        assertEquals(emptyList<Throwable>(), crashes.toList())
    }

    private fun holiday(signing: Signing = Signing.HONEST, sessionFlags: Int = 0, silentOn: Ask? = null, garbageOn: Ask? = null, guestsWelcome: Boolean = false) =
        serving(
            SmbTestServer(
                folders = mapOf("" to listOf("여름 휴가", "beach.jpg"), "여름 휴가" to listOf("a.mp4")),
                files = mapOf("beach.jpg" to TestFile(ByteArray(3_000) { it.toByte() }), "여름 휴가\\a.mp4" to TestFile(ByteArray(10))),
                signing = signing,
                sessionFlags = sessionFlags,
                silentOn = silentOn,
                garbageOn = garbageOn,
                guestsWelcome = guestsWelcome,
            ),
        )

    private fun serving(server: SmbTestServer) = server.also { opened += it }

    private fun clientOf(
        server: SmbTestServer,
        user: String? = server.user,
        password: String = server.password,
        share: String = server.share,
        maxEntries: Int = 50,
        limits: SmbTimeLimits = SmbTimeLimits(),
    ) = SmbRemoteClient(
        RemoteServer("id", "NAS", "127.0.0.1", share, user, server.port),
        { user?.let { Credentials(it, password.toCharArray()) } },
        limits,
        maxEntries,
    ).also { opened += it }

    private fun failureOf(block: () -> Unit): RemoteFailure = assertThrows(RemoteException::class.java) { block() }.failure

    private fun pathOf(vararg names: String): RemotePath = checkNotNull(RemotePath.of(names.toList()))

    @Test
    fun `lists files and folders with size and date`() {
        val listing = clientOf(holiday()).list(RemotePath.ROOT)

        assertEquals(
            listOf(
                RemoteEntry("여름 휴가", isFolder = true, sizeBytes = 0L, modifiedMillis = TEST_FILE_MILLIS),
                RemoteEntry("beach.jpg", isFolder = false, sizeBytes = 3_000L, modifiedMillis = TEST_FILE_MILLIS),
            ),
            listing.entries,
        )
        assertFalse(listing.truncated)
    }

    @Test
    fun `lists a folder inside the share`() {
        assertEquals(listOf("a.mp4"), clientOf(holiday()).list(pathOf("여름 휴가")).entries.map { it.name })
    }

    @Test
    fun `tells the facts of one file`() {
        assertEquals(RemoteEntry("beach.jpg", isFolder = false, sizeBytes = 3_000L, modifiedMillis = TEST_FILE_MILLIS), clientOf(holiday()).entry(pathOf("beach.jpg")))
    }

    @Test
    fun `reads a part from the middle of a file`() {
        val file = clientOf(holiday()).open(pathOf("beach.jpg"))
        val into = ByteArray(100)

        assertEquals(3_000L, file.sizeBytes)
        assertEquals(100, file.read(1_000L, into, 100))
        assertArrayEquals(ByteArray(100) { (1_000 + it).toByte() }, into)
        file.close()
    }

    @Test
    fun `a wrong password is refused by the server`() {
        assertEquals(RemoteFailure.LOGIN_REFUSED, failureOf { clientOf(holiday(), password = "wrong").list(RemotePath.ROOT) })
    }

    @Test
    fun `a server that answers a login with a guest session gets nothing more`() {
        val server = holiday(guestsWelcome = true)

        assertEquals(RemoteFailure.GUEST_INSTEAD, failureOf { clientOf(server, password = "wrong").list(RemotePath.ROOT) })
        assertFalse(Ask.OPEN_SHARE in server.asked)
    }

    @Test
    fun `a server that calls a login an empty session gets nothing more`() {
        val server = holiday(sessionFlags = 2)

        assertEquals(RemoteFailure.GUEST_INSTEAD, failureOf { clientOf(server).list(RemotePath.ROOT) })
        assertFalse(Ask.OPEN_SHARE in server.asked)
    }

    @Test
    fun `a login does not trust replies without a signature`() {
        assertThrows(RemoteException::class.java) { clientOf(holiday(signing = Signing.NONE), limits = quickly).list(RemotePath.ROOT) }
    }

    @Test
    fun `a login does not trust replies with a wrong signature`() {
        assertThrows(RemoteException::class.java) { clientOf(holiday(signing = Signing.WRONG), limits = quickly).list(RemotePath.ROOT) }
    }

    @Test
    fun `a server cannot switch the signatures off by announcing encryption`() {
        val server = serving(SmbTestServer(signing = Signing.NONE, announcesEncryptionButAnswersInTheClear = true))

        assertThrows(RemoteException::class.java) { clientOf(server, limits = briefly).list(RemotePath.ROOT) }
        assertTrue(Ask.OPEN_SHARE in server.asked)
    }

    @Test
    fun `a guest browses a share that welcomes guests`() {
        assertEquals(2, clientOf(holiday(guestsWelcome = true), user = null).list(RemotePath.ROOT).entries.size)
    }

    @Test
    fun `a guest is told when the server wants an account`() {
        assertEquals(RemoteFailure.GUEST_REFUSED, failureOf { clientOf(holiday(), user = null).list(RemotePath.ROOT) })
    }

    @Test
    fun `an unknown share and an unknown file are told apart`() {
        assertEquals(RemoteFailure.NO_SUCH_SHARE, failureOf { clientOf(holiday(), share = "music").list(RemotePath.ROOT) })
        assertEquals(RemoteFailure.NOT_FOUND, failureOf { clientOf(holiday()).open(pathOf("gone.jpg")) })
    }

    @Test
    fun `a port that nobody listens on is unreachable`() {
        val port = ServerSocket(0).use { it.localPort }
        val client = SmbRemoteClient(RemoteServer("id", "NAS", "127.0.0.1", "photos", null, port), { null })

        assertEquals(RemoteFailure.UNREACHABLE, failureOf { client.list(RemotePath.ROOT) })
    }

    @Test
    fun `a server that goes silent at any step gives an answer within the time limit`() {
        val steps = listOf(Ask.NEGOTIATE, Ask.SIGN_IN, Ask.OPEN_SHARE, Ask.OPEN, Ask.LIST)

        steps.forEach { step ->
            val client = clientOf(holiday(silentOn = step), limits = quickly)
            val started = System.nanoTime()

            assertThrows(step.name, RemoteException::class.java) { client.list(RemotePath.ROOT) }
            assertTrue("$step took too long", System.nanoTime() - started < 10_000_000_000L)
        }
    }

    @Test
    fun `a server that falls silent later does not hold the next request or the goodbye`() {
        val server = holiday()
        val client = clientOf(server, limits = briefly)
        client.list(RemotePath.ROOT)
        server.silent = true
        val started = System.nanoTime()

        assertThrows(RemoteException::class.java) { client.list(RemotePath.ROOT) }
        client.close()

        assertTrue(System.nanoTime() - started < 12_000_000_000L)
    }

    @Test
    fun `a silent read ends with no answer`() {
        val file = clientOf(holiday(silentOn = Ask.READ), limits = silentReads).open(pathOf("beach.jpg"))

        assertEquals(RemoteFailure.NO_ANSWER, failureOf { file.read(0L, ByteArray(10), 10) })
    }

    @Test
    fun `a broken reply at any step is a failure and not a crash`() {
        listOf(Ask.NEGOTIATE, Ask.SIGN_IN, Ask.OPEN_SHARE, Ask.OPEN, Ask.LIST).forEach { step ->
            val server = holiday(garbageOn = step)

            assertThrows(step.name, RemoteException::class.java) { clientOf(server).list(RemotePath.ROOT) }
            assertTrue("$step left the connection open", server.everybodyHungUp())
        }
    }

    @Test
    fun `names that could leave the folder are dropped`() {
        val names = listOf("../up.jpg", "..\\up.jpg", "a\u0000b", "sub/inside.jpg", "..", ".", "  ", "fine.jpg")
        val server = serving(SmbTestServer(folders = mapOf("" to names)))

        assertEquals(listOf("fine.jpg"), clientOf(server).list(RemotePath.ROOT).entries.map { it.name })
    }

    @Test
    fun `an endless folder stops at the limit and says so`() {
        val listing = clientOf(serving(SmbTestServer(endlessFolder = true)), maxEntries = 500).list(RemotePath.ROOT)

        assertEquals(500, listing.entries.size)
        assertTrue(listing.truncated)
    }

    @Test
    fun `a long folder may take longer than one answer may`() {
        val names = List(60) { "IMG_$it.jpg" }
        val server = serving(SmbTestServer(folders = mapOf("" to names), listingBytes = 2_048, listingMillis = 600L))

        assertEquals(names, clientOf(server, maxEntries = 100, limits = briefly).list(RemotePath.ROOT).entries.map { it.name })
        assertTrue(server.asked.count { it == Ask.LIST } * 600L > briefly.requestMillis)
    }

    @Test
    fun `links that never end are given up`() {
        val server = serving(SmbTestServer(linkEverywhere = true))

        assertThrows(RemoteException::class.java) { clientOf(server).list(pathOf("loop")) }
        assertTrue(server.asked.count { it == Ask.OPEN } < 100)
    }

    @Test
    fun `a file that is shorter than announced ends the read`() {
        val server = serving(SmbTestServer(folders = mapOf("" to listOf("a.bin")), files = mapOf("a.bin" to TestFile(ByteArray(10), claimedSize = 1_000L))))
        val file = clientOf(server).open(pathOf("a.bin"))

        assertEquals(1_000L, file.sizeBytes)
        assertEquals(-1, file.read(10L, ByteArray(10), 10))
    }

    @Test
    fun `a dropped connection is opened again for the next request`() {
        val server = holiday()
        val client = clientOf(server)
        client.list(RemotePath.ROOT)

        server.dropConnections()

        assertEquals(2, client.list(RemotePath.ROOT).entries.size)
        assertEquals(2, server.connectionsMade)
    }

    private fun waitUntilTheDropIsNoticed() =
        Thread.getAllStackTraces().keys.filter { it.name.startsWith("Packet Reader") }.forEach { it.join(10_000L) }

    @Test
    fun `a connection that was dropped while nobody asked is opened again`() {
        val server = holiday()
        val client = clientOf(server, limits = briefly)
        val file = client.open(pathOf("beach.jpg"))

        server.dropConnections()
        waitUntilTheDropIsNoticed()

        assertEquals(RemoteFailure.CONNECTION_LOST, failureOf { file.read(0L, ByteArray(10), 10) })
        assertEquals(2, client.list(RemotePath.ROOT).entries.size)
        assertEquals(2, server.connectionsMade)
    }

    @Test
    fun `failures do not name the server the user or the password`() {
        val server = holiday()
        val error = assertThrows(RemoteException::class.java) { clientOf(server, password = "secret-word").list(RemotePath.ROOT) }
        val told = error.stackTraceToString()

        listOf("127.0.0.1", server.user, "secret-word", server.share).forEach { assertFalse(it, told.contains(it)) }
        assertNull(error.cause)
    }
}
