package com.doggy.clip_manager.core.designsystem.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.doggy.clip_manager.core.designsystem.R

@Composable
private fun lightColors(): ColorScheme = lightColorScheme(
    primary = colorResource(R.color.clip_teal_40),
    onPrimary = colorResource(R.color.clip_grey_99),
    primaryContainer = colorResource(R.color.clip_teal_90),
    onPrimaryContainer = colorResource(R.color.clip_teal_10),
    secondary = colorResource(R.color.clip_muted_teal_40),
    onSecondary = colorResource(R.color.clip_neutral_100),
    secondaryContainer = colorResource(R.color.clip_muted_teal_90),
    onSecondaryContainer = colorResource(R.color.clip_muted_teal_10),
    tertiary = colorResource(R.color.clip_amber_40),
    onTertiary = colorResource(R.color.clip_grey_99),
    tertiaryContainer = colorResource(R.color.clip_amber_90),
    onTertiaryContainer = colorResource(R.color.clip_amber_10),
    error = colorResource(R.color.clip_red_40),
    onError = colorResource(R.color.clip_grey_99),
    errorContainer = colorResource(R.color.clip_red_90),
    onErrorContainer = colorResource(R.color.clip_red_10),
    background = colorResource(R.color.clip_neutral_98),
    onBackground = colorResource(R.color.clip_grey_10),
    surface = colorResource(R.color.clip_neutral_98),
    surfaceBright = colorResource(R.color.clip_neutral_98),
    surfaceDim = colorResource(R.color.clip_neutral_87),
    surfaceContainerLowest = colorResource(R.color.clip_neutral_100),
    surfaceContainerLow = colorResource(R.color.clip_neutral_96),
    surfaceContainer = colorResource(R.color.clip_neutral_94),
    surfaceContainerHigh = colorResource(R.color.clip_neutral_92),
    surfaceContainerHighest = colorResource(R.color.clip_neutral_90),
    onSurface = colorResource(R.color.clip_grey_10),
    surfaceVariant = colorResource(R.color.clip_teal_grey_90),
    onSurfaceVariant = colorResource(R.color.clip_teal_grey_30),
    outline = colorResource(R.color.clip_teal_grey_50),
    outlineVariant = colorResource(R.color.clip_teal_grey_80),
    inverseSurface = colorResource(R.color.clip_grey_20),
    inverseOnSurface = colorResource(R.color.clip_grey_95),
    inversePrimary = colorResource(R.color.clip_teal_80),
)

@Composable
private fun darkColors(): ColorScheme = darkColorScheme(
    primary = colorResource(R.color.clip_teal_80),
    onPrimary = colorResource(R.color.clip_teal_20),
    primaryContainer = colorResource(R.color.clip_teal_30),
    onPrimaryContainer = colorResource(R.color.clip_teal_90),
    secondary = colorResource(R.color.clip_muted_teal_80),
    onSecondary = colorResource(R.color.clip_muted_teal_20),
    secondaryContainer = colorResource(R.color.clip_muted_teal_30),
    onSecondaryContainer = colorResource(R.color.clip_muted_teal_90),
    tertiary = colorResource(R.color.clip_amber_80),
    onTertiary = colorResource(R.color.clip_amber_20),
    tertiaryContainer = colorResource(R.color.clip_amber_30),
    onTertiaryContainer = colorResource(R.color.clip_amber_90),
    error = colorResource(R.color.clip_red_80),
    onError = colorResource(R.color.clip_red_20),
    errorContainer = colorResource(R.color.clip_red_30),
    onErrorContainer = colorResource(R.color.clip_red_90),
    background = colorResource(R.color.clip_neutral_6),
    onBackground = colorResource(R.color.clip_grey_90),
    surface = colorResource(R.color.clip_neutral_6),
    surfaceBright = colorResource(R.color.clip_neutral_24),
    surfaceDim = colorResource(R.color.clip_neutral_6),
    surfaceContainerLowest = colorResource(R.color.clip_neutral_4),
    surfaceContainerLow = colorResource(R.color.clip_neutral_10),
    surfaceContainer = colorResource(R.color.clip_neutral_12),
    surfaceContainerHigh = colorResource(R.color.clip_neutral_17),
    surfaceContainerHighest = colorResource(R.color.clip_neutral_22),
    onSurface = colorResource(R.color.clip_grey_90),
    surfaceVariant = colorResource(R.color.clip_teal_grey_30),
    onSurfaceVariant = colorResource(R.color.clip_teal_grey_80),
    outline = colorResource(R.color.clip_teal_grey_60),
    outlineVariant = colorResource(R.color.clip_teal_grey_30),
    inverseSurface = colorResource(R.color.clip_grey_90),
    inverseOnSurface = colorResource(R.color.clip_grey_10),
    inversePrimary = colorResource(R.color.clip_teal_40),
)

private val clipShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private fun TextStyle.semiBold() = copy(fontWeight = FontWeight.SemiBold)

private fun TextStyle.tight() = copy(letterSpacing = 0.sp)

private val clipTypography = with(Typography()) {
    copy(
        headlineLarge = headlineLarge.semiBold(),
        headlineMedium = headlineMedium.semiBold(),
        headlineSmall = headlineSmall.semiBold(),
        titleLarge = titleLarge.semiBold().tight(),
        titleMedium = titleMedium.semiBold().tight(),
        titleSmall = titleSmall.semiBold().tight(),
        bodyLarge = bodyLarge.tight(),
        bodyMedium = bodyMedium.tight(),
        bodySmall = bodySmall.tight(),
        labelLarge = labelLarge.tight(),
        labelMedium = labelMedium.tight(),
        labelSmall = labelSmall.tight(),
    )
}

@Composable
fun ClipTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            (if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)).withReadableContainers()
        }
        darkTheme -> darkColors()
        else -> lightColors()
    }
    MaterialTheme(colorScheme = colorScheme, shapes = clipShapes, typography = clipTypography, content = content)
}
