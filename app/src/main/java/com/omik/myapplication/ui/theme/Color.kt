package com.omik.myapplication.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Palette KINTANA.
 *
 * Les couleurs sont exposées via un CompositionLocal afin que les thèmes
 * sombre et clair puissent être appliqués sans dupliquer chaque écran.
 */
data class KintanaPalette(
    val fond: Color,
    val surface: Color,
    val surfaceElevee: Color,
    val bordure: Color,
    val or: Color,
    val orClair: Color,
    val orSombre: Color,
    val textePrimaire: Color,
    val grisTexte: Color,
    val grisPiste: Color,
    val rougeSuppression: Color,
    val voile: Color
)

/** Thème historique de KINTANA : noir pur et or. */
val PaletteSombre = KintanaPalette(
    fond = Color(0xFF000000),
    surface = Color(0xFF141414),
    surfaceElevee = Color(0xFF202020),
    bordure = Color(0xFF2C2C2C),
    or = Color(0xFFE2B34C),
    orClair = Color(0xFFF3C86E),
    orSombre = Color(0xFF6B5420),
    textePrimaire = Color(0xFFFFFFFF),
    grisTexte = Color(0xFFA0A0A0),
    grisPiste = Color(0xFF333333),
    rougeSuppression = Color(0xFFE53935),
    voile = Color(0xCC000000)
)

/** Thème clair, chaleureux et lisible en plein jour. */
val PaletteClair = KintanaPalette(
    fond = Color(0xFFFAF7F0),
    surface = Color(0xFFFFFFFF),
    surfaceElevee = Color(0xFFF0E9DC),
    bordure = Color(0xFFE0D6C4),
    or = Color(0xFF8A6200),
    orClair = Color(0xFFB8860B),
    orSombre = Color(0xFFD8C08A),
    textePrimaire = Color(0xFF1A1A1A),
    grisTexte = Color(0xFF68625A),
    grisPiste = Color(0xFFDDD4C4),
    rougeSuppression = Color(0xFFC62828),
    voile = Color(0xCCFFFFFF)
)

val LocalKintanaPalette = staticCompositionLocalOf { PaletteSombre }

/* Alias historiques, désormais dynamiques : les écrans existants suivent
 * automatiquement le thème sélectionné. */
val KintanaNoirFond: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalKintanaPalette.current.fond

val KintanaNoirSurface: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalKintanaPalette.current.surface

val KintanaNoirSurfaceElevee: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalKintanaPalette.current.surfaceElevee

val KintanaNoirBordure: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalKintanaPalette.current.bordure

val KintanaOr: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalKintanaPalette.current.or

val KintanaOrClair: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalKintanaPalette.current.orClair

val KintanaOrSombre: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalKintanaPalette.current.orSombre

val KintanaBlanc: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalKintanaPalette.current.textePrimaire

val KintanaGrisTexte: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalKintanaPalette.current.grisTexte

val KintanaGrisPiste: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalKintanaPalette.current.grisPiste

val KintanaRougeSuppression: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalKintanaPalette.current.rougeSuppression

val KintanaVoile: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalKintanaPalette.current.voile
