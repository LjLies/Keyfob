// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Indigo with warm amber accents, on lavender-white (or deep ink at night).
private val Light = lightColorScheme(
    primary = Color(0xFF3B4A8C), onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE1FF), onPrimaryContainer = Color(0xFF0E1A52),
    secondary = Color(0xFF5A5D72), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDFE0F9), onSecondaryContainer = Color(0xFF171A2C),
    tertiary = Color(0xFF7D5700), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDEA9), onTertiaryContainer = Color(0xFF271900),
    background = Color(0xFFFBF8FF), onBackground = Color(0xFF1B1B21),
    surface = Color(0xFFFBF8FF), onSurface = Color(0xFF1B1B21),
    surfaceVariant = Color(0xFFE3E1EC), onSurfaceVariant = Color(0xFF46464F),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF5F2FB),
    surfaceContainer = Color(0xFFEFEDF6), surfaceContainerHigh = Color(0xFFE9E7F0),
    surfaceContainerHighest = Color(0xFFE4E1EA),
    outline = Color(0xFF777680), outlineVariant = Color(0xFFC7C5D0),
    error = Color(0xFFBA1A1A), errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFBAC3FF), onPrimary = Color(0xFF23305F),
    primaryContainer = Color(0xFF3A4677), onPrimaryContainer = Color(0xFFDDE1FF),
    secondary = Color(0xFFC3C5DD), onSecondary = Color(0xFF2C2F42),
    secondaryContainer = Color(0xFF434659), onSecondaryContainer = Color(0xFFDFE0F9),
    tertiary = Color(0xFFF7BD48), onTertiary = Color(0xFF422C00),
    tertiaryContainer = Color(0xFF5F4100), onTertiaryContainer = Color(0xFFFFDEA9),
    background = Color(0xFF121318), onBackground = Color(0xFFE4E1EA),
    surface = Color(0xFF121318), onSurface = Color(0xFFE4E1EA),
    surfaceVariant = Color(0xFF46464F), onSurfaceVariant = Color(0xFFC7C5D0),
    surfaceContainerLowest = Color(0xFF0D0E13), surfaceContainerLow = Color(0xFF1B1B21),
    surfaceContainer = Color(0xFF1F1F25), surfaceContainerHigh = Color(0xFF29292F),
    surfaceContainerHighest = Color(0xFF34343A),
    outline = Color(0xFF91909A), outlineVariant = Color(0xFF46464F),
    error = Color(0xFFFFB4AB), errorContainer = Color(0xFF6E1F1A), onErrorContainer = Color(0xFFFFDAD6),
)

/**
 * Colors of the alarm states and of heating/cooling, beyond Material's roles: a soft container
 * with its content color (state icons), and a strong color with the color on it (the current
 * state's button; outlines and icons of the others).
 */
@Immutable
data class StatusColors(
    val armed: Color, val onArmed: Color, val armedStrong: Color, val onArmedStrong: Color,
    val home: Color, val onHome: Color, val homeStrong: Color, val onHomeStrong: Color,
    val disarmed: Color, val onDisarmed: Color, val disarmedStrong: Color, val onDisarmedStrong: Color,
    val heat: Color, val onHeat: Color,
    val cool: Color, val onCool: Color,
)

private val LightStatus = StatusColors(
    armed = Color(0xFFFFDAD5), onArmed = Color(0xFF7A1C17), armedStrong = Color(0xFFB3261E), onArmedStrong = Color.White,
    home = Color(0xFFFFE08F), onHome = Color(0xFF5A4300), homeStrong = Color(0xFF7D5700), onHomeStrong = Color.White,
    disarmed = Color(0xFFC9EFC4), onDisarmed = Color(0xFF14501B), disarmedStrong = Color(0xFF2E6B30), onDisarmedStrong = Color.White,
    heat = Color(0xFFFFDBCB), onHeat = Color(0xFF7A3100),
    cool = Color(0xFFCCE7FF), onCool = Color(0xFF004A75),
)

// At night, deep muted containers with light content, as Material's own dark roles
private val DarkStatus = StatusColors(
    armed = Color(0xFF4F1E1A), onArmed = Color(0xFFFFB4AB), armedStrong = Color(0xFFFFB4AB), onArmedStrong = Color(0xFF690005),
    home = Color(0xFF433400), onHome = Color(0xFFF5D27A), homeStrong = Color(0xFFF2C14E), onHomeStrong = Color(0xFF3F2E00),
    disarmed = Color(0xFF1C3B20), onDisarmed = Color(0xFFA6D8A9), disarmedStrong = Color(0xFF95D5A0), onDisarmedStrong = Color(0xFF0A3912),
    heat = Color(0xFF4E2611), onHeat = Color(0xFFFFB68E),
    cool = Color(0xFF0E3350), onCool = Color(0xFF9CCBFB),
)

val LocalStatusColors = staticCompositionLocalOf { LightStatus }

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

@Composable
fun TextRemoteTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(LocalStatusColors provides if (dark) DarkStatus else LightStatus) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, shapes = AppShapes, content = content)
    }
}
