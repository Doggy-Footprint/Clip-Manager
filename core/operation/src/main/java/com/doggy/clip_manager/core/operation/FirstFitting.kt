package com.doggy.clip_manager.core.operation

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth

@Composable
internal fun FirstFitting(options: List<@Composable () -> Unit>, modifier: Modifier = Modifier) {
    val probes = options.map { option -> @Composable { Box(Modifier.clearAndSetSemantics {}) { option() } } }
    SubcomposeLayout(modifier) { constraints ->
        val chosen = options.indices.firstOrNull { index ->
            subcompose(Probe(index), probes[index]).sumOf { it.maxIntrinsicWidth(constraints.maxHeight) } <= constraints.maxWidth
        } ?: options.lastIndex
        val placeables = subcompose(chosen, options[chosen]).map { it.measure(constraints) }
        val width = constraints.constrainWidth(placeables.maxOfOrNull { it.width } ?: 0)
        val height = constraints.constrainHeight(placeables.maxOfOrNull { it.height } ?: 0)
        layout(width, height) { placeables.forEach { it.place(0, 0) } }
    }
}

private data class Probe(val index: Int)
