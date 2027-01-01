package com.doggy.clip_manager.feature.network

import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerDraftTest {
    private val typed = ServerDraft(host = "192.0.2.10", share = "photos", user = "minji", password = "made-up")

    private fun addressOf(host: String, share: String = ""): Triple<String, Int, String>? =
        typed.copy(host = host, share = share).toServer()?.let { Triple(it.host, it.port, it.share) }

    @Test
    fun `an address may be typed in the ways a user copies it`() {
        listOf("nas.local/photos", "smb://nas.local/photos", "SMB://nas.local/photos/", "\\\\nas.local\\photos", " nas.local/photos ").forEach {
            assertEquals(it, Triple("nas.local", SMB_PORT, "photos"), addressOf(it))
        }
        assertEquals(Triple("nas.local", 4450, "music"), addressOf("nas.local:4450/photos", share = "music"))
        assertEquals(Triple("2001:db8::10", SMB_PORT, "photos"), addressOf("2001:db8::10", share = "/photos/"))
    }

    @Test
    fun `an address that cannot work is named as the problem`() {
        listOf("", "  ", "nas.local:0", "nas.local:99999", "nas.local:x", "two words", "minji@nas.local").forEach {
            assertEquals(it, DraftProblem.HOST, typed.copy(host = it).check())
        }
        listOf("", "photos/2024", "..").forEach { assertEquals(it, DraftProblem.SHARE, typed.copy(share = it).check()) }
    }

    @Test
    fun `an account needs a user and a password and a guest needs neither`() {
        assertNull(typed.check())
        assertEquals(DraftProblem.USER, typed.copy(user = " ").check())
        assertEquals(DraftProblem.PASSWORD, typed.copy(password = "").check())
        assertNull(typed.copy(guest = true, user = "", password = "").check())
        assertNull(typed.copy(guest = true).toServer()?.user)
    }

    @Test
    fun `a saved password is kept only for the same user on the same server`() {
        val editing = ServerDraft(nasServer())

        assertNull(editing.copy(name = "서재", share = "music").check())
        assertEquals(DraftProblem.PASSWORD, editing.copy(host = "192.0.2.11").check())
        assertEquals(DraftProblem.PASSWORD, editing.copy(user = "jisoo").check())
        assertEquals(DraftProblem.PASSWORD, ServerDraft(nasServer(user = null)).copy(guest = false, user = "minji").check())
    }

    @Test
    fun `a restored form has everything but the password`() {
        val savedState = SavedStateHandle()
        savedState.rememberDraft(ServerDraft(nasServer()).copy(name = "서재", password = "made-up"))

        assertEquals(ServerDraft(nasServer()).copy(name = "서재"), savedState.rememberedDraft(listOf(nasServer())))
        savedState.keys().forEach { assertFalse(savedState.get<Any>(it).toString().contains("made-up")) }
        assertNull(savedState.rememberedDraft(emptyList()))
    }

    @Test
    fun `a form does not show its content when it is printed`() {
        assertTrue(listOf("192.0.2.10", "minji", "made-up").none { it in typed.toString() })
    }
}
