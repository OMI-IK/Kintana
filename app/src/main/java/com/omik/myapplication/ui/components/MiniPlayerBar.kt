package com.omik.myapplication.ui.components

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import coil.compose.rememberAsyncImagePainter
import com.omik.myapplication.data.model.Song
import com.omik.myapplication.ui.displayArtist
import com.omik.myapplication.ui.displayTitle
import com.omik.myapplication.ui.theme.KintanaBlanc
import com.omik.myapplication.ui.theme.KintanaEstVinyle
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaNoirBordure
import com.omik.myapplication.ui.theme.KintanaNoirFond
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaNoirSurfaceElevee
import com.omik.myapplication.ui.theme.KintanaOr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MiniPlayerBar(
    song: Song,
    isPlaying: Boolean,
    onPlayPauseClick: () -> Unit,
    onRatingChange: (Float) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val artworkPainter = rememberAsyncImagePainter(model = song.albumArtUri)
    var dominantColor by remember(song.id, song.albumArtUri) { mutableStateOf<Color?>(null) }

    LaunchedEffect(song.id, song.albumArtUri, artworkPainter) {
        snapshotFlow { artworkPainter.state }
            .collectLatest { state ->
                dominantColor = if (state is coil.compose.AsyncImagePainter.State.Success) {
                    val bitmap = runCatching {
                        drawableVersBitmapLogiciel(state.result.drawable, width = 40, height = 40)
                    }.getOrNull()
                    bitmap?.let {
                        withContext(Dispatchers.Default) {
                            runCatching { couleurDominante(it) }.getOrNull()
                        }
                    }
                } else null
            }
    }

    val themeSombre = KintanaNoirFond.red < 0.5f
    val couleursTeintees = dominantColor?.let { couleursMiniLecteur(it, themeSombre) }
    val estVinyle = KintanaEstVinyle
    val backgroundColor = if (estVinyle) {
        couleursTeintees?.first?.let { lerp(KintanaNoirSurface, it, 0.20f) } ?: KintanaNoirSurface
    } else couleursTeintees?.first ?: KintanaNoirSurface
    val outlineColor = if (estVinyle) KintanaNoirBordure else couleursTeintees?.second ?: KintanaNoirBordure
    val fondAnime by animateColorAsState(backgroundColor, tween(280), label = "mini-fond")
    val contourAnime by animateColorAsState(outlineColor, tween(280), label = "mini-contour")

    Row(
        modifier = modifier
            .fillMaxWidth()
            .refletVerre(16.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(fondAnime)
            .background(
                if (estVinyle) Brush.linearGradient(
                    listOf(Color(0x3350D8E8), Color.Transparent, Color(0x22002D56))
                ) else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
            )
            .border(1.5.dp, contourAnime, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(KintanaNoirSurfaceElevee),
            contentAlignment = Alignment.Center
        ) {
            SongArtwork(
                uri = song.albumArtUri,
                artworkPainter = artworkPainter,
                modifier = Modifier.fillMaxSize(),
                rotateVinyl = isPlaying
            )
            if (isPlaying) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(2.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0x99000000))
                        .padding(horizontal = 2.dp, vertical = 2.dp)
                ) {
                    MiniEqualizer(isPlaying = true, color = KintanaOr)
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.displayTitle(),
                color = KintanaBlanc,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = song.displayArtist(),
                color = KintanaGrisTexte,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            RatingBar(
                rating = song.rating,
                onRatingChange = onRatingChange,
                starSize = 17.dp,
                starSpacing = 2.dp,
                activeColor = KintanaOr,
                inactiveColor = KintanaGrisTexte.copy(alpha = 0.6f)
            )
        }

        KintanaPlayPauseButton(
            isPlaying = isPlaying,
            onClick = onPlayPauseClick,
            modifier = Modifier.size(40.dp),
            containerColor = if (estVinyle) KintanaNoirFond else KintanaBlanc,
            contentColor = if (estVinyle) KintanaBlanc else KintanaNoirFond,
            borderColor = if (estVinyle) KintanaOr else Color.Transparent,
            bordure = if (estVinyle) 1.dp else 0.dp,
            iconSize = 24.dp
        )
    }
}

/** Petites barres qui dansent pendant la lecture, superposées à la pochette. */
@Composable
private fun MiniEqualizer(isPlaying: Boolean, color: Color, modifier: Modifier = Modifier) {
    val hauteurs = remember { List(4) { Animatable(0.22f) } }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) {
            hauteurs.forEach { it.animateTo(0.22f, tween(180)) }
            return@LaunchedEffect
        }
        val sommets = listOf(0.95f, 0.48f, 0.82f, 0.38f)
        while (true) {
            coroutineScope {
                hauteurs.forEachIndexed { index, animation ->
                    launch { animation.animateTo(sommets[index], tween(340 + index * 80)) }
                }
            }
            delay(430)
            coroutineScope {
                hauteurs.forEachIndexed { index, animation ->
                    launch { animation.animateTo(0.24f + (index % 2) * 0.12f, tween(300)) }
                }
            }
            delay(390)
        }
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        hauteurs.forEach { animation ->
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(12.dp)
                    // Une mise à l'échelle graphique évite de remesurer les
                    // quatre barres à chaque frame de l'égaliseur.
                    .graphicsLayer {
                        scaleY = animation.value
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .clip(RoundedCornerShape(1.dp))
                    .background(color)
            )
        }
    }
}

private fun drawableVersBitmapLogiciel(drawable: Drawable, width: Int, height: Int): Bitmap {
    require(width > 0 && height > 0) { "La taille du bitmap doit être positive" }

    if (drawable is BitmapDrawable) {
        val source = drawable.bitmap
        val sourceLogicielle = if (source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
                ?: throw IllegalStateException("Impossible de copier la pochette en bitmap logiciel")
        }
        return Bitmap.createScaledBitmap(sourceLogicielle, width, height, true)
    }

    return drawable.toBitmap(width = width, height = height, config = Bitmap.Config.ARGB_8888)
}

internal fun couleursMiniLecteur(couleur: Color, themeSombre: Boolean): Pair<Color, Color> {
    val rouge = couleur.red
    val vert = couleur.green
    val bleu = couleur.blue
    val maximum = maxOf(rouge, vert, bleu)
    val minimum = minOf(rouge, vert, bleu)
    val delta = maximum - minimum
    val teinte = when {
        delta == 0f -> 0f
        maximum == rouge -> 60f * (((vert - bleu) / delta) % 6f)
        maximum == vert -> 60f * ((bleu - rouge) / delta + 2f)
        else -> 60f * ((rouge - vert) / delta + 4f)
    }.let { if (it < 0f) it + 360f else it }
    val saturationSource = if (maximum == 0f) 0f else delta / maximum
    val saturation = if (saturationSource < 0.12f) saturationSource else maxOf(saturationSource, 0.46f)
    val valeurFond = if (themeSombre) maximum.coerceIn(0.38f, 0.46f) else maximum.coerceIn(0.90f, 0.97f)
    val valeurContour = if (themeSombre) {
        (valeurFond + 0.23f).coerceAtMost(0.72f)
    } else {
        (valeurFond - 0.24f).coerceAtLeast(0.68f)
    }
    return Color.hsv(teinte, saturation, valeurFond) to Color.hsv(teinte, saturation, valeurContour)
}

private fun couleurDominante(bitmap: Bitmap): Color? {
    if (bitmap.width == 0 || bitmap.height == 0) return null
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    return couleurDominanteDepuisPixels(pixels)
}

internal fun couleurDominanteDepuisPixels(pixels: IntArray): Color? {
    if (pixels.isEmpty()) return null
    val toutes = HashMap<Int, Int>()
    val visibles = HashMap<Int, Int>()
    val chromatiques = HashMap<Int, Int>()
    var nombreChromatique = 0
    for (pixel in pixels) {
        if (((pixel ushr 24) and 0xFF) < 160) continue
        val rouge = (pixel ushr 16) and 0xFF
        val vert = (pixel ushr 8) and 0xFF
        val bleu = pixel and 0xFF
        val maximum = maxOf(rouge, vert, bleu)
        val minimum = minOf(rouge, vert, bleu)
        val delta = maximum - minimum
        val key = ((rouge shr 4) shl 8) or ((vert shr 4) shl 4) or (bleu shr 4)
        toutes[key] = (toutes[key] ?: 0) + 1
        if (maximum >= 40) visibles[key] = (visibles[key] ?: 0) + 1
        if (maximum >= 48 && maximum > 0 && delta.toFloat() / maximum >= 0.18f) {
            chromatiques[key] = (chromatiques[key] ?: 0) + 1
            nombreChromatique++
        }
    }
    val buckets = when {
        nombreChromatique >= maxOf(4, pixels.size / 200) -> chromatiques
        visibles.isNotEmpty() -> visibles
        else -> toutes
    }
    val key = buckets.maxByOrNull { it.value }?.key ?: return null
    return Color(
        red = (((key shr 8) and 0xF) * 16 + 8) / 255f,
        green = (((key shr 4) and 0xF) * 16 + 8) / 255f,
        blue = ((key and 0xF) * 16 + 8) / 255f
    )
}
