package com.doggy.clip_manager.feature.network

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
class ServerStoreTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val keys = KeysInMemory()
    private lateinit var folder: File

    @Before
    fun openFolder() {
        folder = temporary.newFolder()
    }

    private val file: File get() = File(folder, "servers")

    private fun passwordOf(store: ServerStore, id: String): String? = store.credentialsOf(id)?.password?.concatToString()

    @Test
    fun `a saved server and its password are there after a restart`() {
        storeIn(folder, keys).save(nasServer(), "made-up".toCharArray())

        val reopened = storeIn(folder, keys).apply { load() }

        assertEquals(SavedServers.Readable(listOf(nasServer())), reopened.saved.value)
        assertEquals("minji", reopened.credentialsOf("nas-id")?.user)
        assertEquals("made-up", passwordOf(reopened, "nas-id"))
    }

    @Test
    fun `nothing of a server is readable in the file`() {
        storeIn(folder, keys).save(nasServer(), "made-up".toCharArray())

        val text = file.readBytes().toString(Charsets.ISO_8859_1)

        listOf("192.0.2.10", "minji", "made-up", "photos", "nas-id").forEach { assertFalse(it, text.contains(it)) }
    }

    @Test
    fun `an edit without a new password keeps the old one`() {
        val store = storeIn(folder, keys)
        store.save(nasServer(), "made-up".toCharArray())

        store.save(nasServer(name = "서재 NAS"), newPassword = null)

        assertEquals(SavedServers.Readable(listOf(nasServer(name = "서재 NAS"))), store.saved.value)
        assertEquals("made-up", passwordOf(store, "nas-id"))
    }

    @Test
    fun `a server that becomes a guest server forgets its password`() {
        val store = storeIn(folder, keys)
        store.save(nasServer(), "made-up".toCharArray())

        store.save(nasServer(user = null), newPassword = null)
        store.save(nasServer(), newPassword = null)

        assertEquals("", passwordOf(store, "nas-id"))
    }

    @Test
    fun `a removed server is gone and the others stay`() {
        val store = storeIn(folder, keys)
        store.save(nasServer(), "one".toCharArray())
        store.save(nasServer(id = "other"), "two".toCharArray())

        store.remove("nas-id")

        assertNull(store.server("nas-id"))
        assertEquals("two", passwordOf(store, "other"))
    }

    @Test
    fun `servers whose key is gone are kept until the user starts over`() {
        storeIn(folder, keys).save(nasServer(), "made-up".toCharArray())
        val before = file.readBytes()
        val store = storeIn(folder, KeysInMemory()).apply { load() }

        assertEquals(SavedServers.Unreadable, store.saved.value)
        assertThrows(UnreadableServersException::class.java) { store.save(nasServer(id = "new"), "x".toCharArray()) }
        assertArrayEquals(before, file.readBytes())

        store.startOver()
        store.save(nasServer(id = "new"), "x".toCharArray())

        assertEquals("x", passwordOf(store, "new"))
    }

    @Test
    fun `a changed file is unreadable and not half read`() {
        storeIn(folder, keys).save(nasServer(), "made-up".toCharArray())
        file.writeBytes(file.readBytes().also { it[it.size - 1] = (it.last() + 1).toByte() })

        assertEquals(SavedServers.Unreadable, storeIn(folder, keys).apply { load() }.saved.value)
    }

    @Test
    fun `a server does not show its address when it is printed`() {
        val printed = nasServer().toString()

        listOf("192.0.2.10", "minji", "photos", "거실").forEach { assertFalse(it, printed.contains(it)) }
    }
}
