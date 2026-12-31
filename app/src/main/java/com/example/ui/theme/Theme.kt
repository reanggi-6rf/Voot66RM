package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class CyberExtendedColors(
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val violet: Color,
    val violetContainer: Color,
    val elevatedSurface: Color,
    val terminalBg: Color,
    val terminalText: Color,
    val terminalPrompt: Color
)

private val DarkCyberExtended = CyberExtendedColors(
    success = CyberEmerald,
    successContainer = CyberEmeraldContainer,
    warning = CyberAmber,
    warningContainer = CyberAmberContainer,
    danger = CyberCrimson,
    dangerContainer = CyberCrimsonContainer,
    violet = CyberViolet,
    violetContainer = CyberVioletContainer,
    elevatedSurface = CyberSurfaceElevated,
    terminalBg = Color(0xFF05080D),
    terminalText = Color(0xFFE2E8F0),
    terminalPrompt = CyberEmerald
)

private val LightCyberExtended = CyberExtendedColors(
    success = LightEmeraldSecondary,
    successContainer = Color(0xFFD1FAE5),
    warning = Color(0xFFD97706),
    warningContainer = Color(0xFFFEF3C7),
    danger = Color(0xFFDC2626),
    dangerContainer = Color(0xFFFEE2E2),
    violet = Color(0xFF7C3AED),
    violetContainer = Color(0xFFEDE9FE),
    elevatedSurface = Color(0xFFF1F5F9),
    terminalBg = Color(0xFF0B111A),
    terminalText = Color(0xFFE2E8F0),
    terminalPrompt = CyberEmerald
)

val LocalCyberColors = staticCompositionLocalOf { DarkCyberExtended }

private val DarkCyberColorScheme = darkColorScheme(
    primary = CyberCyan,
    onPrimary = CyberOnCyan,
    primaryContainer = CyberCyanContainer,
    onPrimaryContainer = CyberCyan,
    secondary = CyberEmerald,
    onSecondary = Color(0xFF002419),
    secondaryContainer = CyberEmeraldContainer,
    onSecondaryContainer = CyberEmerald,
    tertiary = CyberViolet,
    onTertiary = Color.White,
    tertiaryContainer = CyberVioletContainer,
    onTertiaryContainer = Color(0xFFDDD6FE),
    background = CyberBg,
    onBackground = CyberTextPrimary,
    surface = CyberSurface,
    onSurface = CyberTextPrimary,
    surfaceVariant = CyberSurfaceVariant,
    onSurfaceVariant = CyberTextSecondary,
    surfaceContainerLowest = CyberBg,
    surfaceContainerLow = CyberSurface,
    surfaceContainer = CyberSurfaceVariant,
    surfaceContainerHigh = CyberSurfaceElevated,
    surfaceContainerHighest = Color(0xFF223044),
    outline = CyberOutline,
    outlineVariant = CyberOutlineSubtle,
    error = CyberCrimson,
    onError = Color.White,
    errorContainer = CyberCrimsonContainer,
    onErrorContainer = Color(0xFFFCA5A5)
)

private val LightCyberColorScheme = lightColorScheme(
    primary = LightCyanPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF075985),
    secondary = LightEmeraldSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF065F46),
    tertiary = Color(0xFF7C3AED),
    onTertiary = Color.White,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFDC2626),
    onError = Color.White
)

val CyberShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun HackerToolkitTheme(
    darkTheme: Boolean = true,
    accentCyanHex: Long? = null,
    content: @Composable () -> Unit
) {
    val baseScheme = if (darkTheme) DarkCyberColorScheme else LightCyberColorScheme
    val colorScheme = if (accentCyanHex != null && darkTheme) {
        val customAccent = Color(accentCyanHex)
        baseScheme.copy(
            primary = customAccent,
            onPrimaryContainer = customAccent
        )
    } else {
        baseScheme
    }
    val extended = if (darkTheme) DarkCyberExtended else LightCyberExtended

    CompositionLocalProvider(LocalCyberColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CyberTypography,
            shapes = CyberShapes,
            content = content
        )
    }
}
