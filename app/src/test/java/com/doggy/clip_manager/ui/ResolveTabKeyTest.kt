package com.doggy.clip_manager.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ResolveTabKeyTest {

    @Test
    fun missingTab_fallsBackToFirstTab() {
        val result = resolveTabKey(TabKey.Tab("gone"), listOf("files", "a"))

        assertEquals(TabKey.Tab("files"), result)
    }

    @Test
    fun presentTab_returnsUnchanged() {
        val key = TabKey.Tab("a")

        val result = resolveTabKey(key, listOf("files", "a"))

        assertEquals(key, result)
    }

    @Test
    fun settings_returnsUnchanged() {
        val result = resolveTabKey(TabKey.Settings, listOf("files"))

        assertEquals(TabKey.Settings, result)
    }

    @Test
    fun noTabs_fallsBackToSettings() {
        val result = resolveTabKey(TabKey.Tab("gone"), emptyList())

        assertEquals(TabKey.Settings, result)
    }
}

class StartTabKeyTest {

    @Test
    fun storedTab_isTheStart() {
        assertEquals(TabKey.Tab("a"), startTabKey("a", listOf("files", "a")))
    }

    @Test
    fun nothingStored_startsAtTheFirstTab() {
        assertEquals(TabKey.Tab("files"), startTabKey(null, listOf("files", "a")))
    }

    @Test
    fun storedTabThatIsGone_startsAtTheFirstTab() {
        assertEquals(TabKey.Tab("files"), startTabKey("gone", listOf("files", "a")))
    }
}
