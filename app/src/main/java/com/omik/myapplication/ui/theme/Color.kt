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
    val voile: Color,
    val estVinyle: Boolean = false,
    val estClair: Boolean = false,
    val clairAlpha: Float = if (estClair) 1f else 0f,
    val vinyleAlpha: Float = if (estVinyle) 1f else 0f
)

/** Thème historique de KINTANA : noir pur et or. */
val PaletteSombre = KintanaPalette(
    fond = Color(0xFF000000),
    surface = Color(0xFF141414),
    surfaceElevee = Color(0xFF202020),
    bordure = Color(0xFF2C2C2C),
    or = Color(0xFFFFD700),
    orClair = Color(0xFFFFE680),
    orSombre = Color(0xFF8A6900),
    textePrimaire = Color(0xFFFFFFFF),
    grisTexte = Color(0xFFA0A0A0),
    grisPiste = Color(0xFF333333),
    rougeSuppression = Color(0xFFE53935),
    voile = Color(0xCC000000)
)

/** Thème clair crème, avec un coin inférieur gauche plus profond et lisible. */
val PaletteClair = KintanaPalette(
    fond = Color(0xFFF7F0DE),
    surface = Color(0xFFFFFCF4),
    surfaceElevee = Color(0xFFF1E7D2),
    bordure = Color(0xFFDED0B6),
    or = Color(0xFF8A6200),
    orClair = Color(0xFFB8860B),
    orSombre = Color(0xFFD8C08A),
    textePrimaire = Color(0xFF1A1A1A),
    grisTexte = Color(0xFF68625A),
    grisPiste = Color(0xFFDDD4C4),
    rougeSuppression = Color(0xFFC62828),
    voile = Color(0xCCFFF9ED),
    estClair = true
)

/** Variante inspirée de la maquette : bleu nuit, reflets turquoise et or lumineux. */
val PaletteVinyle = KintanaPalette(
    fond = Color(0xFF071431),
    surface = Color(0xFF102A4B),
    surfaceElevee = Color(0xFF18375B),
    bordure = Color(0xFF3A9FB6),
    or = Color(0xFFFFD74F),
    orClair = Color(0xFFFFECA2),
    orSombre = Color(0xFFA9801C),
    textePrimaire = Color(0xFFF4F8FF),
    grisTexte = Color(0xFFB3CEE0),
    grisPiste = Color(0xFF38536C),
    rougeSuppression = Color(0xFFFF7774),
    voile = Color(0xDD031027),
    estVinyle = true
)

val LocalKintanaPalette = staticCompositionLocalOf { PaletteSombre }

/** Les écrans laissent apparaître le fond atmosphérique seulement dans cette variante. */
val KintanaFondEcran: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalKintanaPalette.current.clairAlpha > 0.001f || LocalKintanaPalette.current.vinyleAlpha > 0.001f) Color.Transparent else LocalKintanaPalette.current.fond

val KintanaEstVinyle: Boolean
    @Composable
    @ReadOnlyComposable
    get() = LocalKintanaPalette.current.estVinyle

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
