package io.github.lv0rd.tinreader.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext

@Composable
fun AppThemeSettings.isDark(): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/**
 * App theme: Material 3 with Material You wallpaper colors (Android 12+, supported by One UI)
 * or a chosen accent, light/dark/system, and an optional pure-black AMOLED mode.
 */
@Composable
fun TinReaderTheme(settings: AppThemeSettings = AppThemeSettings(), content: @Composable () -> Unit) {
    val dark = settings.isDark()
    val context = LocalContext.current
    var scheme = when {
        settings.accent == Accent.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        else -> {
            val seed = if (settings.accent == Accent.DYNAMIC) Color(Accent.SLATE.argb) else Color(settings.accent.argb)
            schemeFromSeed(seed, dark)
        }
    }
    if (dark && settings.amoled) scheme = scheme.amoled()
    MaterialTheme(colorScheme = scheme, content = content)
}

private fun schemeFromSeed(seed: Color, dark: Boolean): ColorScheme =
    if (dark) {
        val primary = lerp(seed, Color.White, 0.35f)
        darkColorScheme(
            primary = primary,
            onPrimary = lerp(seed, Color.Black, 0.6f),
            primaryContainer = lerp(seed, Color.Black, 0.45f),
            onPrimaryContainer = lerp(seed, Color.White, 0.8f),
            secondary = lerp(primary, Color.Gray, 0.35f),
            secondaryContainer = lerp(seed, Color(0xFF1A1C1E), 0.75f),
            onSecondaryContainer = lerp(seed, Color.White, 0.85f),
            surfaceVariant = lerp(seed, Color(0xFF2A2D31), 0.88f),
        )
    } else {
        lightColorScheme(
            primary = seed,
            onPrimary = Color.White,
            primaryContainer = lerp(seed, Color.White, 0.8f),
            onPrimaryContainer = lerp(seed, Color.Black, 0.6f),
            secondary = lerp(seed, Color.Gray, 0.4f),
            secondaryContainer = lerp(seed, Color.White, 0.86f),
            onSecondaryContainer = lerp(seed, Color.Black, 0.65f),
            surfaceVariant = lerp(seed, Color(0xFFE7E9EC), 0.88f),
        )
    }

private fun ColorScheme.amoled(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF111111),
    surfaceContainerHigh = Color(0xFF181818),
    surfaceContainerHighest = Color(0xFF202020),
)
