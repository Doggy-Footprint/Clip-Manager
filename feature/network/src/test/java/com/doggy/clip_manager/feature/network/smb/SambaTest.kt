package com.doggy.clip_manager.feature.network.smb

import com.doggy.clip_manager.feature.network.Credentials
import com.doggy.clip_manager.feature.network.RemoteException
import com.doggy.clip_manager.feature.network.RemoteFailure
import com.doggy.clip_manager.feature.network.RemotePath
import com.doggy.clip_manager.feature.network.RemoteServer
import com.doggy.clip_manager.feature.network.provider.BlockReader
import com.doggy.clip_manager.feature.network.provider.writeTo
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Properties
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class SambaTest(private val protection: String) {
    private val servers = Properties().apply { File(checkNotNull(System.getProperty("clip.samba"))).reader().use(::load) }
    private val folder = File(servers.getProperty("files"))
    private val opened = ArrayList<AutoCloseable>()

    @After
    fun closeClients() = opened.forEach { it.close() }

    private fun clientOf(password: String = servers.getProperty("password"), share: String = "photos", guest: Boolean = false): SmbRemoteClient {
        val user = servers.getProperty("user").takeUnless { guest }
        val server = RemoteServer("id", "NAS", "127.0.0.1", share, user, servers.getProperty("$protection.port").toInt())
        return SmbRemoteClient(server, { user?.let { Credentials(it, password.toCharArray()) } }).also { opened += it }
    }

    private fun failureOf(block: () -> Unit): RemoteFailure = assertThrows(RemoteException::class.java) { block() }.failure

    private val clip = checkNotNull(RemotePath.of(listOf("여름 휴가", "clip.bin")))
    private val clipOnDisk = File(folder, "여름 휴가/clip.bin")

    @Test
    fun `signs in and lists the share and a folder in it`() {
        val client = clientOf()

        val top = client.list(RemotePath.ROOT).entries.associateBy { it.name }
        val inside = client.list(checkNotNull(clip.parent)).entries.single()

        assertEquals(setOf("여름 휴가", "note.txt"), top.keys)
        assertEquals(true, top.getValue("여름 휴가").isFolder)
        assertEquals(6L, top.getValue("note.txt").sizeBytes)
        assertEquals(clipOnDisk.length(), inside.sizeBytes)
        assertEquals(clipOnDisk.lastModified() / 1_000, checkNotNull(inside.modifiedMillis) / 1_000)
        assertEquals(inside.sizeBytes, client.entry(clip).sizeBytes)
    }

    @Test
    fun `refuses a wrong password`() {
        assertEquals(RemoteFailure.LOGIN_REFUSED, failureOf { clientOf(password = "wrong").list(RemotePath.ROOT) })
    }

    @Test
    fun `refuses a guest`() {
        assertEquals(RemoteFailure.GUEST_REFUSED, failureOf { clientOf(guest = true).list(RemotePath.ROOT) })
    }

    @Test
    fun `tells an unknown share and an unknown file apart`() {
        assertEquals(RemoteFailure.NO_SUCH_SHARE, failureOf { clientOf(share = "music").list(RemotePath.ROOT) })
        assertEquals(RemoteFailure.NOT_FOUND, failureOf { clientOf().open(checkNotNull(RemotePath.of(listOf("gone.bin")))) })
    }

    @Test
    fun `reads from the middle of a file`() {
        val into = ByteArray(1_000)

        clientOf().open(clip).use { file -> assertEquals(1_000, file.read(2_000_000L, into, 1_000)) }

        assertArrayEquals(clipOnDisk.readBytes().copyOfRange(2_000_000, 2_001_000), into)
    }

    @Test
    fun `downloads a whole file unchanged`() {
        val received = ByteArrayOutputStream()

        BlockReader(clientOf().open(clip)).use { it.writeTo(received) }

        assertArrayEquals(clipOnDisk.readBytes(), received.toByteArray())
    }

    private companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun protections() = listOf("signed", "sealed")
    }
}
