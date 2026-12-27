package com.doggy.clip_manager.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance

private const val READABLE_CONTRAST = 4.5f
private const val CONTAINER_TINT = 0.3f

internal fun contrast(a: Color, b: Color): Float {
    val (darker, lighter) = listOf(a.luminance(), b.luminance()).sorted()
    return (lighter + 0.05f) / (darker + 0.05f)
}

internal fun ColorScheme.withReadableContainers(): ColorScheme {
    val containers = listOf(primaryContainer, secondaryContainer, errorContainer)
    if (containers.all { contrast(onSurfaceVariant, it) >= READABLE_CONTRAST }) return this
    fun tinted(accent: Color) = accent.copy(alpha = CONTAINER_TINT).compositeOver(surface)
    return copy(
        primaryContainer = tinted(primary),
        onPrimaryContainer = onSurface,
        secondaryContainer = tinted(secondary),
        onSecondaryContainer = onSurface,
        errorContainer = tinted(error),
        onErrorContainer = onSurface,
    )
}
