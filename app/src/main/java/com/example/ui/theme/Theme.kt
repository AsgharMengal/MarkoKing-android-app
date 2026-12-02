package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun MarkoKingTheme(
    darkTheme: Boolean = true,
    accentColor: Color = NeonCyan,
    content: @Composable () -> Unit,
) {
    val colorScheme =
        if (darkTheme) {
            darkColorScheme(
                primary = accentColor,
                onPrimary = Color.Black,
                secondary = ElectricPurple,
                onSecondary = Color.White,
                tertiary = StarGold,
                background = DeepSpaceBg,
                onBackground = TextPrimaryDark,
                surface = DeepCardBg,
                onSurface = TextPrimaryDark,
                surfaceVariant = DeepSurfaceElevated,
                onSurfaceVariant = TextSecondaryDark,
                outline = DeepBorder,
                error = StatusOffline,
                onError = Color.White,
            )
        } else {
            lightColorScheme(
                primary = accentColor,
                onPrimary = Color.Black,
                secondary = ElectricPurple,
                onSecondary = Color.White,
                tertiary = StarGold,
                background = LightBg,
                onBackground = TextPrimaryLight,
                surface = LightCardBg,
                onSurface = TextPrimaryLight,
                surfaceVariant = Color(0xFFE2E8F0),
                onSurfaceVariant = TextSecondaryLight,
                outline = LightBorder,
                error = StatusOffline,
                onError = Color.White,
            )
        }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
