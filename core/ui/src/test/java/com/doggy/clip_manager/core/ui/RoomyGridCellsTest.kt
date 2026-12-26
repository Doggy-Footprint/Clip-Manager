package com.doggy.clip_manager.core.ui

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class RoomyGridCellsTest {
    private val cells = RoomyGridCells(96.dp)

    private fun columnsIn(widthDp: Int): Int =
        with(cells) { Density(2f).calculateCrossAxisCellSizes(availableSize = widthDp * 2, spacing = 8).size }

    @Test
    fun cellsGrow_onlyWhereThereIsRoom() {
        assertEquals(listOf(3, 6, 8), listOf(360, 599, 1188).map(::columnsIn))
    }
}
