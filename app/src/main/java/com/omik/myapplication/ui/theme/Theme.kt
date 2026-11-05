package com.omik.myapplication.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

private val KintanaColorSchemeSombre = darkColorScheme(
    primary = PaletteSombre.or,
    onPrimary = PaletteSombre.fond,
    primaryContainer = PaletteSombre.surfaceElevee,
    onPrimaryContainer = PaletteSombre.or,
    secondary = PaletteSombre.orClair,
    onSecondary = PaletteSombre.fond,
    background = PaletteSombre.fond,
    onBackground = PaletteSombre.textePrimaire,
    surface = PaletteSombre.surface,
    onSurface = PaletteSombre.textePrimaire,
    surfaceVariant = PaletteSombre.surfaceElevee,
    onSurfaceVariant = PaletteSombre.grisTexte,
    outline = PaletteSombre.bordure
)

private val KintanaColorSchemeClair = lightColorScheme(
    primary = PaletteClair.or,
    onPrimary = PaletteClair.fond,
    primaryContainer = PaletteClair.surfaceElevee,
    onPrimaryContainer = PaletteClair.or,
    secondary = PaletteClair.orClair,
    onSecondary = PaletteClair.fond,
    background = PaletteClair.fond,
    onBackground = PaletteClair.textePrimaire,
    surface = PaletteClair.surface,
    onSurface = PaletteClair.textePrimaire,
    surfaceVariant = PaletteClair.surfaceElevee,
    onSurfaceVariant = PaletteClair.grisTexte,
    outline = PaletteClair.bordure
)

@Composable
fun KintanaTheme(
    themeMode: ThemeMode = ThemeMode.SOMBRE,
    content: @Composable () -> Unit
) {
    val sombre = when (themeMode) {
        ThemeMode.SOMBRE -> true
        ThemeMode.CLAIR -> false
        ThemeMode.SYSTEME -> isSystemInDarkTheme()
    }
    val palette = if (sombre) PaletteSombre else PaletteClair

    CompositionLocalProvider(LocalKintanaPalette provides palette) {
        MaterialTheme(
            colorScheme = if (sombre) KintanaColorSchemeSombre else KintanaColorSchemeClair,
            typography = Typography,
            content = content
        )
    }
}
