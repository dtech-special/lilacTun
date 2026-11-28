package com.lilactun.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import com.lilactun.app.model.AccentPalette
import com.lilactun.app.model.AppSettings

private data class Seed(val accent: Color, val darkBackground: Color)

private fun seedOf(p: AccentPalette): Seed = when (p) {
    AccentPalette.LILAC -> Seed(Color(0xFFC4B5FD), Color(0xFF121117))
    AccentPalette.OCHRE -> Seed(Color(0xFFE0B25A), Color(0xFF16130E))
    AccentPalette.CURRANT -> Seed(Color(0xFFE48DB5), Color(0xFF181015))
    AccentPalette.SAGE -> Seed(Color(0xFFA8C8A0), Color(0xFF10140F))
    AccentPalette.LAGOON -> Seed(Color(0xFF8EC9D6), Color(0xFF0E1416))
}

val PaletteSwatches: Map<AccentPalette, Color> = AccentPalette.entries.associateWith { seedOf(it).accent }

/** Строит согласованную тёмную или светлую схему из одного акцентного цвета. */
fun buildColorScheme(palette: AccentPalette, dark: Boolean): ColorScheme {
    val seed = seedOf(palette)
    val a = seed.accent
    val black = Color.Black
    val white = Color.White
    return if (dark) {
        val bg = seed.darkBackground
        val secondary = lerp(a, Color(0xFF9E9AA8), 0.55f)
        val tertiary = lerp(a, Color(0xFFF2B8C6), 0.5f)
        darkColorScheme(
            primary = a,
            onPrimary = lerp(a, black, 0.78f),
            primaryContainer = lerp(a, black, 0.62f),
            onPrimaryContainer = lerp(a, white, 0.72f),
            secondary = secondary,
            onSecondary = lerp(secondary, black, 0.8f),
            secondaryContainer = lerp(bg, a, 0.22f),
            onSecondaryContainer = lerp(secondary, white, 0.75f),
            tertiary = tertiary,
            onTertiary = lerp(tertiary, black, 0.8f),
            tertiaryContainer = lerp(bg, tertiary, 0.28f),
            onTertiaryContainer = lerp(tertiary, white, 0.7f),
            background = bg,
            onBackground = Color(0xFFE6E1E9),
            surface = bg,
            onSurface = Color(0xFFE6E1E9),
            surfaceVariant = lerp(bg, a, 0.14f),
            onSurfaceVariant = Color(0xFFC9C4D0),
            surfaceTint = a,
            outline = Color(0xFF938F99),
            outlineVariant = lerp(bg, a, 0.2f),
            surfaceContainerLowest = lerp(bg, black, 0.3f),
            surfaceContainerLow = lerp(bg, a, 0.04f),
            surfaceContainer = lerp(bg, a, 0.07f),
            surfaceContainerHigh = lerp(bg, a, 0.1f),
            surfaceContainerHighest = lerp(bg, a, 0.14f),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005)
        )
    } else {
        val primary = lerp(a, black, 0.45f)
        val bg = lerp(white, a, 0.05f)
        val secondary = lerp(primary, Color(0xFF6E6A78), 0.5f)
        val tertiary = lerp(primary, Color(0xFFB0476B), 0.45f)
        lightColorScheme(
            primary = primary,
            onPrimary = white,
            primaryContainer = lerp(white, a, 0.45f),
            onPrimaryContainer = lerp(a, black, 0.8f),
            secondary = secondary,
            onSecondary = white,
            secondaryContainer = lerp(white, a, 0.28f),
            onSecondaryContainer = lerp(secondary, black, 0.7f),
            tertiary = tertiary,
            onTertiary = white,
            tertiaryContainer = lerp(white, tertiary, 0.25f),
            onTertiaryContainer = lerp(tertiary, black, 0.7f),
            background = bg,
            onBackground = Color(0xFF1C1B20),
            surface = bg,
            onSurface = Color(0xFF1C1B20),
            surfaceVariant = lerp(white, a, 0.2f),
            onSurfaceVariant = Color(0xFF49454F),
            surfaceTint = primary,
            outline = Color(0xFF7A757F),
            outlineVariant = lerp(white, a, 0.35f),
            surfaceContainerLowest = white,
            surfaceContainerLow = lerp(white, a, 0.08f),
            surfaceContainer = lerp(white, a, 0.12f),
            surfaceContainerHigh = lerp(white, a, 0.16f),
            surfaceContainerHighest = lerp(white, a, 0.2f),
            error = Color(0xFFBA1A1A),
            onError = white
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LilacTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        else -> buildColorScheme(settings.palette, dark)
    }
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MotionScheme.expressive(),
        typography = rememberLilacTypography(),
        content = content
    )
}
