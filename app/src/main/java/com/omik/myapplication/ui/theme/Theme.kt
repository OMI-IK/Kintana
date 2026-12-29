package com.omik.myapplication.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsControllerCompat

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

private val transitionDuree = tween<Float>(durationMillis = 320)

/** Une seule interpolation pilote désormais toute la palette, au lieu d'un animateur par couleur. */
private fun KintanaPalette.lerpVers(cible: KintanaPalette, fraction: Float): KintanaPalette = copy(
    fond = lerp(fond, cible.fond, fraction),
    surface = lerp(surface, cible.surface, fraction),
    surfaceElevee = lerp(surfaceElevee, cible.surfaceElevee, fraction),
    bordure = lerp(bordure, cible.bordure, fraction),
    or = lerp(or, cible.or, fraction),
    orClair = lerp(orClair, cible.orClair, fraction),
    orSombre = lerp(orSombre, cible.orSombre, fraction),
    textePrimaire = lerp(textePrimaire, cible.textePrimaire, fraction),
    grisTexte = lerp(grisTexte, cible.grisTexte, fraction),
    grisPiste = lerp(grisPiste, cible.grisPiste, fraction),
    rougeSuppression = lerp(rougeSuppression, cible.rougeSuppression, fraction),
    voile = lerp(voile, cible.voile, fraction),
    estVinyle = cible.estVinyle,
    estClair = cible.estClair,
    clairAlpha = clairAlpha + (cible.clairAlpha - clairAlpha) * fraction,
    vinyleAlpha = vinyleAlpha + (cible.vinyleAlpha - vinyleAlpha) * fraction
)

/** Les couleurs Material suivent la même progression que la palette KINTANA. */
private fun ColorScheme.lerpVers(cible: ColorScheme, fraction: Float): ColorScheme = cible.copy(
    primary = lerp(primary, cible.primary, fraction),
    onPrimary = lerp(onPrimary, cible.onPrimary, fraction),
    primaryContainer = lerp(primaryContainer, cible.primaryContainer, fraction),
    onPrimaryContainer = lerp(onPrimaryContainer, cible.onPrimaryContainer, fraction),
    secondary = lerp(secondary, cible.secondary, fraction),
    onSecondary = lerp(onSecondary, cible.onSecondary, fraction),
    background = lerp(background, cible.background, fraction),
    onBackground = lerp(onBackground, cible.onBackground, fraction),
    surface = lerp(surface, cible.surface, fraction),
    onSurface = lerp(onSurface, cible.onSurface, fraction),
    surfaceVariant = lerp(surfaceVariant, cible.surfaceVariant, fraction),
    onSurfaceVariant = lerp(onSurfaceVariant, cible.onSurfaceVariant, fraction),
    outline = lerp(outline, cible.outline, fraction)
)

private data class ApparenceKintana(
    val palette: KintanaPalette,
    val colorScheme: ColorScheme
)

/**
 * Fondu des couleurs KINTANA : une seule animation (et donc une seule
 * recomposition par frame) remplace les douze animateurs de palette et les
 * douze animateurs de ColorScheme utilisés auparavant.
 */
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
    val cible = ApparenceKintana(palette, colorScheme)

    var apparenceCible by remember { mutableStateOf(cible) }
    var apparenceDepart by remember { mutableStateOf(cible) }
    var apparenceCourante by remember { mutableStateOf(cible) }
    val progressionAnimatable = remember { Animatable(1f) }

    LaunchedEffect(palette) {
        if (apparenceCible.palette === palette) return@LaunchedEffect
        // On part de l'apparence réellement affichée : un changement en cours
        // de fondu enchaîne sans saut brutal.
        apparenceDepart = apparenceCourante
        apparenceCible = cible
        progressionAnimatable.snapTo(0f)
        progressionAnimatable.animateTo(1f, transitionDuree)
    }

    val progression = progressionAnimatable.value
    val apparence = if (progression >= 1f) {
        apparenceCible
    } else {
        ApparenceKintana(
            palette = apparenceDepart.palette.lerpVers(apparenceCible.palette, progression),
            colorScheme = apparenceDepart.colorScheme.lerpVers(apparenceCible.colorScheme, progression)
        )
    }
    SideEffect { apparenceCourante = apparence }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val controller = WindowInsetsControllerCompat(window, view)
            controller.isAppearanceLightStatusBars = !sombre
            controller.isAppearanceLightNavigationBars = !sombre
        }
    }

    CompositionLocalProvider(LocalKintanaPalette provides apparence.palette) {
        MaterialTheme(
            colorScheme = apparence.colorScheme,
            typography = Typography,
            content = content
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
