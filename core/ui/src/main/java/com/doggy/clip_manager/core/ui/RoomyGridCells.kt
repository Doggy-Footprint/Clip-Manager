package com.doggy.clip_manager.core.ui

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val ROOMY_WIDTH = 600.dp
private const val ROOMY_GROWTH = 1.5f

fun Dp.roomyIn(width: Dp): Dp = if (width >= ROOMY_WIDTH) this * ROOMY_GROWTH else this

data class RoomyGridCells(private val minSize: Dp) : GridCells {
    override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> =
        with(GridCells.Adaptive(minSize.roomyIn(availableSize.toDp()))) { calculateCrossAxisCellSizes(availableSize, spacing) }
}
