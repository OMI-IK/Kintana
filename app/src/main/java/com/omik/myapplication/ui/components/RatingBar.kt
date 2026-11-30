package com.omik.myapplication.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.omik.myapplication.ui.theme.KintanaOr
import com.omik.myapplication.ui.theme.KintanaOrSombre
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * Notation par étoiles dessinée au Canvas.
 *
 * Le remplissage est découpé par le contour même de l'étoile : une note
 * partielle produit donc une seule étoile à moitié pleine, avec une séparation
 * verticale nette, au lieu d'une forme tronquée par un rectangle. Le remplissage
 * est animé et un léger rebond accompagne chaque changement de note.
 */
@Composable
fun RatingBar(
    rating: Float,
    onRatingChange: ((Float) -> Unit)? = null,
    starSize: Dp = 24.dp,
    starSpacing: Dp = 1.dp,
    activeColor: Color = KintanaOr,
    inactiveColor: Color = KintanaOrSombre,
    modifier: Modifier = Modifier
) {
    val note = rating.coerceIn(0f, 5f)
    val rebond = remember { Animatable(1f) }
    val premierRendu = remember { mutableStateOf(true) }
    LaunchedEffect(note) {
        if (premierRendu.value) {
            premierRendu.value = false
            return@LaunchedEffect
        }
        rebond.snapTo(1.06f)
        rebond.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 560f))
    }

    Row(
        modifier = modifier
            .semantics {
                contentDescription = if (note <= 0f) {
                    "Non noté"
                } else {
                    "Note : ${String.format(Locale.US, "%.1f", note).replace('.', ',')} sur 5"
                }
                if (onRatingChange != null) role = Role.Button
            }
            .graphicsLayer {
                scaleX = rebond.value
                scaleY = rebond.value
            },
        horizontalArrangement = Arrangement.spacedBy(starSpacing)
    ) {
        for (i in 1..5) {
            val starIndex = i.toFloat()
            val cible = (note - (starIndex - 1f)).coerceIn(0f, 1f)
            val remplissage by animateFloatAsState(
                targetValue = cible,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 320f),
                label = "etoile-remplissage-$i"
            )

            val pointerModifier = if (onRatingChange != null) {
                Modifier.pointerInput(note, i) {
                    detectTapGestures { offset ->
                        val demi = offset.x < size.width / 2f
                        val nouvelleNote = if (demi) starIndex - 0.5f else starIndex
                        // Re-cliquer sur la note exacte la retire (retour à « non noté »).
                        onRatingChange(if (note == nouvelleNote) 0f else nouvelleNote)
                    }
                }
            } else Modifier

            Box(
                modifier = Modifier
                    .size(starSize)
                    .then(pointerModifier)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cote = size.minDimension
                    val contour = cheminEtoile(cote)
                    val epaisseur = (cote * 0.075f).coerceAtLeast(1f)

                    // Étoile vide : contour fin et lisible.
                    drawPath(
                        path = contour,
                        color = inactiveColor,
                        style = Stroke(
                            width = epaisseur,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    // Remplissage exact, découpé par la silhouette de l'étoile.
                    if (remplissage > 0f) {
                        clipPath(contour) {
                            drawRect(
                                color = activeColor,
                                size = Size(
                                    width = size.width * remplissage,
                                    height = size.height
                                )
                            )
                        }
                    }

                    // Contour supérieur pour garder une séparation franche.
                    drawPath(
                        path = contour,
                        color = inactiveColor.copy(alpha = if (remplissage > 0f) 0.55f else 1f),
                        style = Stroke(
                            width = epaisseur,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }
        }
    }
}

/** Construit une étoile à cinq branches parfaitement symétrique. */
private fun cheminEtoile(cote: Float): Path {
    val path = Path()
    val centre = cote / 2f
    val rayonExterieur = cote * 0.46f
    val rayonInterieur = rayonExterieur * 0.42f

    for (i in 0 until 10) {
        val rayon = if (i % 2 == 0) rayonExterieur else rayonInterieur
        val angle = Math.toRadians(-90.0 + i * 36.0)
        val x = centre + rayon * cos(angle).toFloat()
        val y = centre + rayon * sin(angle).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}
