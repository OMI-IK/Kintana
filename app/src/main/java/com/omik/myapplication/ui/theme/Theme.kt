package com.omik.myapplication.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color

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

private val KintanaColorSchemeVinyle = darkColorScheme(
    primary = PaletteVinyle.or,
    onPrimary = PaletteVinyle.fond,
    primaryContainer = PaletteVinyle.surfaceElevee,
    onPrimaryContainer = PaletteVinyle.orClair,
    secondary = Color(0xFF8CDDED),
    onSecondary = PaletteVinyle.fond,
    background = PaletteVinyle.fond,
    onBackground = PaletteVinyle.textePrimaire,
    surface = PaletteVinyle.surface,
    onSurface = PaletteVinyle.textePrimaire,
    surfaceVariant = PaletteVinyle.surfaceElevee,
    onSurfaceVariant = PaletteVinyle.grisTexte,
    outline = PaletteVinyle.bordure
)

private val transitionDuree = tween<Color>(durationMillis = 320)

/** Fondu des couleurs KINTANA : le changement de thème n'est plus une bascule sèche. */
@Composable
private fun KintanaPalette.animee(): KintanaPalette {
    val animFond by animateColorAsState(fond, transitionDuree, label = "palette-fond")
    val animSurface by animateColorAsState(surface, transitionDuree, label = "palette-surface")
    val animSurfaceElevee by animateColorAsState(surfaceElevee, transitionDuree, label = "palette-surface-elevee")
    val animBordure by animateColorAsState(bordure, transitionDuree, label = "palette-bordure")
    val animOr by animateColorAsState(or, transitionDuree, label = "palette-or")
    val animOrClair by animateColorAsState(orClair, transitionDuree, label = "palette-or-clair")
    val animOrSombre by animateColorAsState(orSombre, transitionDuree, label = "palette-or-sombre")
    val animTexte by animateColorAsState(textePrimaire, transitionDuree, label = "palette-texte")
    val animGrisTexte by animateColorAsState(grisTexte, transitionDuree, label = "palette-gris-texte")
    val animGrisPiste by animateColorAsState(grisPiste, transitionDuree, label = "palette-gris-piste")
    val animRouge by animateColorAsState(rougeSuppression, transitionDuree, label = "palette-rouge")
    val animVoile by animateColorAsState(voile, transitionDuree, label = "palette-voile")
    return KintanaPalette(
        fond = animFond,
        surface = animSurface,
        surfaceElevee = animSurfaceElevee,
        bordure = animBordure,
        or = animOr,
        orClair = animOrClair,
        orSombre = animOrSombre,
        textePrimaire = animTexte,
        grisTexte = animGrisTexte,
        grisPiste = animGrisPiste,
        rougeSuppression = animRouge,
        voile = animVoile,
        estVinyle = estVinyle,
        estClair = estClair
    )
}

/** Les composants Material suivent le même fondu que la palette KINTANA. */
@Composable
private fun ColorScheme.animee(): ColorScheme = copy(
    primary = animateColorAsState(primary, transitionDuree, label = "cs-primary").value,
    onPrimary = animateColorAsState(onPrimary, transitionDuree, label = "cs-on-primary").value,
    primaryContainer = animateColorAsState(primaryContainer, transitionDuree, label = "cs-primary-container").value,
    onPrimaryContainer = animateColorAsState(onPrimaryContainer, transitionDuree, label = "cs-on-primary-container").value,
    secondary = animateColorAsState(secondary, transitionDuree, label = "cs-secondary").value,
    onSecondary = animateColorAsState(onSecondary, transitionDuree, label = "cs-on-secondary").value,
    background = animateColorAsState(background, transitionDuree, label = "cs-background").value,
    onBackground = animateColorAsState(onBackground, transitionDuree, label = "cs-on-background").value,
    surface = animateColorAsState(surface, transitionDuree, label = "cs-surface").value,
    onSurface = animateColorAsState(onSurface, transitionDuree, label = "cs-on-surface").value,
    surfaceVariant = animateColorAsState(surfaceVariant, transitionDuree, label = "cs-surface-variant").value,
    onSurfaceVariant = animateColorAsState(onSurfaceVariant, transitionDuree, label = "cs-on-surface-variant").value,
    outline = animateColorAsState(outline, transitionDuree, label = "cs-outline").value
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
        ThemeMode.VINYLE -> true
    }
    val palette = when {
        themeMode == ThemeMode.VINYLE -> PaletteVinyle
        sombre -> PaletteSombre
        else -> PaletteClair
    }
    val colorScheme = when {
        themeMode == ThemeMode.VINYLE -> KintanaColorSchemeVinyle
        sombre -> KintanaColorSchemeSombre
        else -> KintanaColorSchemeClair
    }

    CompositionLocalProvider(LocalKintanaPalette provides palette.animee()) {
        MaterialTheme(
            colorScheme = colorScheme.animee(),
            typography = Typography,
            content = content
        )
    }
}
