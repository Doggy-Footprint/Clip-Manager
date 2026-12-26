package com.doggy.clip_manager.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class MergeGroupTest {
    private val trilogy = MergeGroup(1, MediaKind.VIDEO, listOf("a", "b", "c"))
    private val pair = MergeGroup(2, MediaKind.VIDEO, listOf("d", "e"))

    @Test
    fun presentIn_dropsMissingMembersAndKeepsThePlayOrder() {
        assertEquals(
            listOf(trilogy.copy(fingerprints = listOf("a", "c")), pair),
            listOf(trilogy, pair).presentIn(setOf("c", "a", "e", "d", "unrelated")),
        )
    }

    @Test
    fun presentIn_leavesOutAGroupWithOneOrNoPresentMember() {
        assertEquals(emptyList<MergeGroup>(), listOf(trilogy, pair).presentIn(setOf("a", "unrelated")))
    }
}
