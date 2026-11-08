package com.omik.myapplication.ui.components

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import com.omik.myapplication.ui.theme.KintanaOr

/** Pochette locale : le disque ne remplace l’image que si elle est absente ou illisible. */
@Composable
fun SongArtwork(
    uri: Uri?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    artworkPainter: AsyncImagePainter? = null
) {
    val painter = artworkPainter ?: rememberAsyncImagePainter(model = uri)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (uri == null || painter.state is AsyncImagePainter.State.Error) {
            VinylPlaceholder(modifier = Modifier.fillMaxSize())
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

/** Icône sobre de disque vinyle, dessinée dans la surface existante. */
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
