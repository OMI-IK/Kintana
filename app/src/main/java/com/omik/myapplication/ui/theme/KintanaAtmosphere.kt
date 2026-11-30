package com.omik.myapplication.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Fond local et immobile : les halos restent derrière le texte et les pochettes.
 * Les pinceaux sont construits une seule fois par taille/palette via drawWithCache :
 * un changement d'écran ne recalcule pas les dégradés plein écran.
 */
@Composable
fun KintanaAtmosphere(modifier: Modifier = Modifier) {
    val palette = LocalKintanaPalette.current
    if (!palette.estVinyle && !palette.estClair) return
    Box(modifier.drawWithCache {
        if (palette.estClair) {
            val coin = Brush.radialGradient(
                colors = listOf(Color(0x663F3425), Color(0x222E261B), Color.Transparent),
                center = Offset(size.width * 0.04f, size.height * 0.96f),
                radius = size.minDimension * 0.86f
            )
            val diagonal = Brush.linearGradient(
                colors = listOf(Color(0x22FFFFFF), Color.Transparent, Color(0x110B0B0B)),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            )
            onDrawBehind {
                drawRect(Color(0xFFF7F0DE))
                drawRect(brush = coin)
                drawRect(brush = diagonal)
            }
        } else {
            val nuit = Brush.linearGradient(
                colors = listOf(Color(0xFF081735), Color(0xFF0B1D43), Color(0xFF06132E)),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            )
            val haloHaut = Brush.radialGradient(
                colors = listOf(Color(0x6634C5D6), Color.Transparent),
                center = Offset(size.width * 0.90f, size.height * 0.12f),
                radius = size.width * 0.65f
            )
            val haloGauche = Brush.radialGradient(
                colors = listOf(Color(0x4D03AEC5), Color.Transparent),
                center = Offset(size.width * 0.12f, size.height * 0.58f),
                radius = size.width * 0.83f
            )
            val haloBas = Brush.radialGradient(
                colors = listOf(Color(0x4D21B7D0), Color.Transparent),
                center = Offset(size.width * 0.88f, size.height * 0.88f),
                radius = size.width * 0.75f
            )
            onDrawBehind {
                drawRect(brush = nuit)
                drawRect(brush = haloHaut)
                drawRect(brush = haloGauche)
                drawRect(brush = haloBas)
            }
        }
    })
}
