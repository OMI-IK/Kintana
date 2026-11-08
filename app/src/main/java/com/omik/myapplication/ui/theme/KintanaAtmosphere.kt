package com.omik.myapplication.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** Fond local et immobile : les halos restent derrière le texte et les pochettes. */
@Composable
fun KintanaAtmosphere(modifier: Modifier = Modifier) {
    val palette = LocalKintanaPalette.current
    if (!palette.estVinyle && !palette.estClair) return
    Canvas(modifier = modifier) {
        if (palette.estClair) {
            drawRect(Color(0xFFF7F0DE))
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x663F3425), Color(0x222E261B), Color.Transparent),
                    center = Offset(size.width * 0.04f, size.height * 0.96f),
                    radius = size.minDimension * 0.86f
                )
            )
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0x22FFFFFF), Color.Transparent, Color(0x110B0B0B)),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                )
            )
        } else {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF081735), Color(0xFF0B1D43), Color(0xFF06132E)),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x6634C5D6), Color.Transparent),
                    center = Offset(size.width * 0.90f, size.height * 0.12f),
                    radius = size.width * 0.65f
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x4D03AEC5), Color.Transparent),
                    center = Offset(size.width * 0.12f, size.height * 0.58f),
                    radius = size.width * 0.83f
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x4D21B7D0), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.88f),
                    radius = size.width * 0.75f
                )
            )
        }
    }
}
