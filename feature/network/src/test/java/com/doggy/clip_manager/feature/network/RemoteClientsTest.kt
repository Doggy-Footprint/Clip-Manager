package com.doggy.clip_manager.feature.network

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RemoteClientsTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private lateinit var folder: File
    private val made = ArrayList<FakeRemoteClient>()
    private val clients by lazy {
        RemoteClients(storeIn(folder).apply { save(nasServer(), "made-up".toCharArray()) }) { FakeRemoteClient().also { made += it } }
    }

    @Before
    fun openFolder() {
        folder = temporary.newFolder()
    }

    @Test
    fun `a server that the user did not tap has no client`() {
        assertNull(clients.alreadyTapped("nas-id"))
        assertEquals(0, made.size)
    }

    @Test
    fun `a tapped server keeps one client until it is forgotten`() {
        val first = clients.tapped("nas-id")

        assertSame(first, clients.tapped("nas-id"))
        assertSame(first, clients.alreadyTapped("nas-id"))

        assertSame(first, clients.forget("nas-id"))

        assertNull(clients.alreadyTapped("nas-id"))
        assertNotSame(first, clients.tapped("nas-id"))
    }

    @Test
    fun `a server that is not saved cannot be tapped`() {
        assertThrows(RemoteException::class.java) { clients.tapped("gone") }
    }
}
