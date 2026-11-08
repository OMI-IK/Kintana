package com.omik.myapplication.ui.components

import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import com.omik.myapplication.ui.theme.KintanaOr
import kotlin.math.roundToInt

/** La pochette locale reste intacte ; le disque ne la remplace que si elle est absente ou illisible. */
@Composable
fun SongArtwork(
    uri: Uri?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    artworkPainter: AsyncImagePainter? = null,
    showVinylFallback: Boolean = false,
    rotateVinyl: Boolean = true
) {
    val painter = artworkPainter ?: rememberAsyncImagePainter(model = uri)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (uri == null || painter.state is AsyncImagePainter.State.Error) {
            if (showVinylFallback) {
                AnimatedVinylPlaceholder(rotating = rotateVinyl, modifier = Modifier.fillMaxSize())
            } else {
                Box(
                    modifier = Modifier.fillMaxSize().background(Color(0xFF152233)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = contentDescription ?: "Pochette absente",
                        tint = KintanaOr,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        } else {
            Image(
                painter = painter,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/** Le même angle est conservé pendant une pause, puis la rotation reprend sans saut. */
@Composable
private fun AnimatedVinylPlaceholder(rotating: Boolean, modifier: Modifier = Modifier) {
    val angle = remember { Animatable(0f) }
    LaunchedEffect(rotating) {
        if (rotating) {
            while (true) {
                val remaining = (360f - angle.value).coerceAtLeast(0f)
                angle.animateTo(
                    targetValue = 360f,
                    animationSpec = tween(
                        durationMillis = (12_000f * remaining / 360f).roundToInt().coerceAtLeast(1),
                        easing = LinearEasing
                    )
                )
                angle.snapTo(0f)
            }
        }
    }
    val couleurCentre = KintanaOr
    Canvas(modifier = modifier.graphicsLayer { rotationZ = angle.value }) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.46f
        val topLeft = Offset(center.x - radius, center.y - radius)
        val diskSize = Size(radius * 2f, radius * 2f)
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF526C7D), Color(0xFF0A1624), Color(0xFF344C5F), Color(0xFF070E18)),
                start = topLeft,
                end = Offset(center.x + radius, center.y + radius)
            ),
            radius = radius,
            center = center
        )
        drawArc(
            color = Color(0xCC70D7DF),
            startAngle = 205f,
            sweepAngle = 42f,
            useCenter = false,
            topLeft = topLeft,
            size = diskSize,
            style = Stroke(width = radius * 0.085f)
        )
        drawArc(
            color = Color(0xB8FFE39A),
            startAngle = 20f,
            sweepAngle = 29f,
            useCenter = false,
            topLeft = topLeft,
            size = diskSize,
            style = Stroke(width = radius * 0.055f)
        )
        for (step in 1..7) {
            drawCircle(
                color = Color(0xB880BFC6),
                radius = radius * (0.30f + step * 0.085f),
                center = center,
                style = Stroke(width = (size.minDimension * 0.007f).coerceAtLeast(0.7f))
            )
        }
        drawCircle(color = Color(0xFF0A151F), radius = radius * 0.27f, center = center)
        drawCircle(
            brush = Brush.sweepGradient(listOf(couleurCentre, Color(0xFFFFF0A8), Color(0xFF9D6E20), couleurCentre)),
            radius = radius * 0.205f,
            center = center
        )
        drawCircle(color = Color(0xFF41D3D9), radius = radius * 0.225f, center = center, style = Stroke(width = size.minDimension * 0.012f))
        drawCircle(color = Color(0xFF18222B), radius = radius * 0.055f, center = center)
    }
}

/** Placeholder historique des anciens thèmes, conservé sans changement visuel. */
@Composable
fun VinylPlaceholder(modifier: Modifier = Modifier) {
    val couleurCentre = KintanaOr
    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.46f
        drawCircle(color = Color(0xFF101820), radius = radius, center = center)
        val groove = Color(0xFF3A4650)
        listOf(0.78f, 0.62f, 0.46f).forEach { ratio ->
            drawCircle(
                color = groove,
                radius = radius * ratio,
                center = center,
                style = Stroke(width = (size.minDimension * 0.012f).coerceAtLeast(1f))
            )
        }
        drawCircle(color = couleurCentre, radius = radius * 0.22f, center = center)
        drawCircle(color = Color(0xFF18222B), radius = radius * 0.07f, center = center)
    }
}
