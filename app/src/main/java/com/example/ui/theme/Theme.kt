package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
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

private val ViolaDarkColorScheme = darkColorScheme(
    primary = VioletNeon,
    onPrimary = VioletMidnight,
    primaryContainer = PurpleGlowSoft,
    onPrimaryContainer = GoldBright,
    secondary = RosePink,
    onSecondary = WhiteCrisp,
    secondaryContainer = VioletElevated,
    onSecondaryContainer = WhiteCrisp,
    tertiary = GoldRoyal,
    onTertiary = VioletMidnight,
    background = VioletMidnight,
    onBackground = WhiteCrisp,
    surface = VioletDeep,
    onSurface = WhiteCrisp,
    surfaceVariant = VioletSurface,
    onSurfaceVariant = SilverMuted,
    outline = VioletBorder,
    outlineVariant = VioletElevated,
    error = RubyAlert,
    onError = WhiteCrisp
)

private val ViolaLightColorScheme = lightColorScheme(
    primary = VioletDeep,
    onPrimary = GoldBright,
    primaryContainer = VioletNeon.copy(alpha = 0.24f),
    onPrimaryContainer = VioletMidnight,
    secondary = RosePink,
    onSecondary = WhiteCrisp,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = VioletMidnight,
    tertiary = GoldRoyal,
    onTertiary = VioletMidnight,
    background = LightBg,
    onBackground = VioletMidnight,
    surface = LightSurface,
    onSurface = VioletMidnight,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Color(0xFF1E3A8A),
    outline = Color(0xFF93C5FD),
    error = RubyAlert,
    onError = WhiteCrisp
)

val AshrafShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun AshrafChatTheme(
    darkTheme: Boolean = true,
    layoutDirection: LayoutDirection = LayoutDirection.Rtl,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) ViolaDarkColorScheme else ViolaLightColorScheme
    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AshrafTypography,
            shapes = AshrafShapes,
            content = content
        )
    }
}
