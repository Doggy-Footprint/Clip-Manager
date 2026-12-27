package com.doggy.clip_manager.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadableContainersTest {
    private val lightWithMidToneContainers = lightColorScheme(
        surface = Color(0xFFFAF8FF),
        onSurface = Color(0xFF1A1B20),
        onSurfaceVariant = Color(0xFF40434B),
        primary = Color(0xFF2A4174),
        primaryContainer = Color(0xFF5E73A9),
        onPrimaryContainer = Color.White,
        secondary = Color(0xFF3C4255),
        secondaryContainer = Color(0xFF6E7488),
        onSecondaryContainer = Color.White,
        error = Color(0xFF740006),
        errorContainer = Color(0xFFDA342E),
        onErrorContainer = Color.White,
    )

    private val darkWithMidToneContainers = darkColorScheme(
        surface = Color(0xFF121318),
        onSurface = Color(0xFFFCFAFF),
        onSurfaceVariant = Color(0xFFC9CAD4),
        primary = Color(0xFFB7CAFF),
        primaryContainer = Color(0xFF7A90C8),
        onPrimaryContainer = Color.Black,
        secondary = Color(0xFFC4CAE1),
        secondaryContainer = Color(0xFF8A90A5),
        onSecondaryContainer = Color.Black,
        error = Color(0xFFFFD2CC),
        errorContainer = Color(0xFFFF5449),
        onErrorContainer = Color.Black,
    )

    private fun ColorScheme.weakestTextOnAContainer(): Float {
        val texts = listOf(onSurface, onSurfaceVariant, primary)
        val pairs = listOf(
            primaryContainer to onPrimaryContainer,
            secondaryContainer to onSecondaryContainer,
            errorContainer to onErrorContainer,
        )
        return pairs.minOf { (container, own) -> (texts + own).minOf { contrast(it, container) } }
    }

    @Test
    fun aPhoneWithMidToneContainers_getsContainersEveryTextIsReadableOn() {
        listOf(lightWithMidToneContainers, darkWithMidToneContainers).forEach { fromThePhone ->
            assertTrue(fromThePhone.weakestTextOnAContainer() < 4.5f)

            val weakest = fromThePhone.withReadableContainers().weakestTextOnAContainer()

            assertTrue("weakest contrast is $weakest", weakest >= 4.5f)
        }
    }

    @Test
    fun aSelectedItem_staysApartFromTheOnesAroundIt() {
        listOf(lightWithMidToneContainers, darkWithMidToneContainers).map { it.withReadableContainers() }.forEach {
            assertTrue(contrast(it.secondaryContainer, it.surface) >= 1.25f)
        }
    }

    @Test
    fun aPhoneWithReadableContainers_keepsItsOwnColors() {
        listOf(lightColorScheme(), darkColorScheme()).forEach { fromThePhone ->
            assertEquals(fromThePhone.toString(), fromThePhone.withReadableContainers().toString())
        }
    }
}
