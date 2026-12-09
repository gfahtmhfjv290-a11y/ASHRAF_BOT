package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

private val AshrafDarkColorScheme = darkColorScheme(
    primary = GoldRoyal,
    onPrimary = NavyMidnight,
    primaryContainer = GoldSoft,
    onPrimaryContainer = GoldBright,
    secondary = CyanVoice,
    onSecondary = NavyMidnight,
    secondaryContainer = NavyElevated,
    onSecondaryContainer = WhiteCrisp,
    tertiary = GoldBright,
    onTertiary = NavyMidnight,
    background = NavyMidnight,
    onBackground = WhiteCrisp,
    surface = NavyDeep,
    onSurface = WhiteCrisp,
    surfaceVariant = NavySurface,
    onSurfaceVariant = SilverMuted,
    outline = NavyBorder,
    outlineVariant = NavyElevated,
    error = RubyAlert,
    onError = WhiteCrisp
)

private val AshrafLightColorScheme = lightColorScheme(
    primary = NavyDeep,
    onPrimary = GoldBright,
    primaryContainer = GoldBright.copy(alpha = 0.25f),
    onPrimaryContainer = NavyMidnight,
    secondary = GoldDeep,
    onSecondary = WhiteCrisp,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = NavyMidnight,
    tertiary = GoldRoyal,
    onTertiary = NavyMidnight,
    background = LightBg,
    onBackground = NavyMidnight,
    surface = LightSurface,
    onSurface = NavyMidnight,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = RubyAlert,
    onError = WhiteCrisp
)

val AshrafShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AshrafChatTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) AshrafDarkColorScheme else AshrafLightColorScheme
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AshrafTypography,
            shapes = AshrafShapes,
            content = content
        )
    }
}
