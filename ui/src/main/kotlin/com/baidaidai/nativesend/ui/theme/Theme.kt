package com.baidaidai.nativesend.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColorScheme = lightColorScheme(
    primary = Mint,
    onPrimary = Color.White,
    primaryContainer = MintContainer,
    onPrimaryContainer = Color(color = 0xFF002118),
    secondary = Color(color = 0xFF50645A),
    onSecondary = Color.White,
    secondaryContainer = Color(color = 0xFFD3E8DB),
    onSecondaryContainer = Color(color = 0xFF102118),
    tertiary = Color(color = 0xFF3C6472),
    tertiaryContainer = Color(color = 0xFFC0E9F9),
    onTertiaryContainer = Color(color = 0xFF001F29),
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Color(color = 0xFFDDE6DE),
    onSurfaceVariant = Color(color = 0xFF414A44),
    outline = Color(color = 0xFF717B73),
    outlineVariant = Color(color = 0xFFCBD5CC),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(color = 0xFFEEF3EC),
    surfaceContainer = Color(color = 0xFFE8EFE7),
    surfaceContainerHigh = Color(color = 0xFFE3EAE2),
    surfaceContainerHighest = Color(color = 0xFFDDE5DC),
)
private val DarkColorScheme = darkColorScheme(
    primary = MintDark,
    onPrimary = Color(color = 0xFF00382C),
    primaryContainer = Color(color = 0xFF005140),
    onPrimaryContainer = MintContainer,
    secondary = Color(color = 0xFFB7CCBF),
    secondaryContainer = Color(color = 0xFF394D42),
    onSecondaryContainer = Color(color = 0xFFD3E8DB),
    tertiary = Color(color = 0xFFA4CDDD),
    tertiaryContainer = Color(color = 0xFF224C5A),
    background = Color(color = 0xFF0F1511),
    onBackground = Color(color = 0xFFE1E8DF),
    surface = Color(color = 0xFF0F1511),
    onSurface = Color(color = 0xFFE1E8DF),
    surfaceVariant = Color(color = 0xFF414A44),
    onSurfaceVariant = Color(color = 0xFFC0CAC1),
    outline = Color(color = 0xFF8B958D),
    outlineVariant = Color(color = 0xFF414A44),
    surfaceContainerLowest = Color(color = 0xFF0A100C),
    surfaceContainerLow = Color(color = 0xFF171D18),
    surfaceContainer = Color(color = 0xFF1B211C),
    surfaceContainerHigh = Color(color = 0xFF252C26),
    surfaceContainerHighest = Color(color = 0xFF303730),
)

@Composable
fun NativesendTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context = context) else dynamicLightColorScheme(context = context)
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    MaterialTheme(
        colorScheme = colors,
        typography = Typography,
        content = content,
    )
}
