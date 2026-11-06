package com.omik.myapplication.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Ajoute un reflet blanc légèrement irisé sur le bord droit d'une surface vitrée.
 * Le reflet est volontairement contenu dans la bordure et ne recouvre pas son contenu.
 */
fun Modifier.refletVerre(rayons: Dp): Modifier = drawWithCache {
    val marge = 1.dp.toPx()
    val largeurHalo = 5.dp.toPx()
    val largeurEclat = 1.dp.toPx()
    val rayon = (rayons.toPx() - marge).coerceAtLeast(0f)
    val halo = Brush.horizontalGradient(
        colorStops = arrayOf(
            0f to Color.Transparent,
            0.62f to Color.White.copy(alpha = 0.01f),
            0.80f to Color(0xFFB8F4FF).copy(alpha = 0.08f),
            0.93f to Color(0xFFD7FCFF).copy(alpha = 0.19f),
            1f to Color.White.copy(alpha = 0.34f)
        ),
        startX = 0f,
        endX = size.width
    )
    val eclat = Brush.horizontalGradient(
        colorStops = arrayOf(
            0f to Color.Transparent,
            0.68f to Color.White.copy(alpha = 0.015f),
            0.84f to Color(0xFFB8F4FF).copy(alpha = 0.20f),
            0.95f to Color(0xFFE7FFFF).copy(alpha = 0.48f),
            1f to Color.White.copy(alpha = 0.62f)
        ),
        startX = 0f,
        endX = size.width
    )
    val tailleInterieure = Size(
        width = (size.width - marge * 2).coerceAtLeast(0f),
        height = (size.height - marge * 2).coerceAtLeast(0f)
    )
    val coin = CornerRadius(rayon)

    onDrawWithContent {
        drawContent()
        if (tailleInterieure.width > 0f && tailleInterieure.height > 0f) {
            drawRoundRect(
                brush = halo,
                topLeft = Offset(marge, marge),
                size = tailleInterieure,
                cornerRadius = coin,
                style = Stroke(width = largeurHalo)
            )
            drawRoundRect(
                brush = eclat,
                topLeft = Offset(marge, marge),
                size = tailleInterieure,
                cornerRadius = coin,
                style = Stroke(width = largeurEclat)
            )
        }
    }
}
