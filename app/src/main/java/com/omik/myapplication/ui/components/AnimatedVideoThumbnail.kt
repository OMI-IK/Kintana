package com.omik.myapplication.ui.components

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.omik.myapplication.data.model.Video
import com.omik.myapplication.ui.theme.KintanaNoirSurfaceElevee
import com.omik.myapplication.ui.theme.KintanaOr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Miniature vidéo animée silencieuse : extrait quelques images clés basse résolution
 * réparties sur la durée de la vidéo et les enchaîne en fondu. Ne démarre aucun
 * lecteur audio/vidéo et n'interrompt donc jamais la musique en cours.
 */
@Composable
fun AnimatedVideoPreviewThumbnail(
    video: Video,
    modifier: Modifier = Modifier,
    frameDelayMs: Long = 1_400L
) {
    val context = LocalContext.current
    var frames by remember(video.id) { mutableStateOf<List<Bitmap>>(emptyList()) }
    var currentFrameIndex by remember(video.id) { mutableIntStateOf(0) }

    LaunchedEffect(video.id) {
        frames = withContext(Dispatchers.IO) {
            extractPreviewFrames(context, video)
        }
    }

    LaunchedEffect(frames) {
        if (frames.size <= 1) return@LaunchedEffect
        while (true) {
            delay(frameDelayMs)
            currentFrameIndex = (currentFrameIndex + 1) % frames.size
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(KintanaNoirSurfaceElevee),
        contentAlignment = Alignment.Center
    ) {
        if (frames.isEmpty()) {
            Icon(
                imageVector = Icons.Default.Videocam,
                contentDescription = null,
                tint = KintanaOr,
                modifier = Modifier.size(28.dp)
            )
        } else {
            val activeBitmap = frames[currentFrameIndex.coerceIn(0, frames.lastIndex)]
            Crossfade(
                targetState = activeBitmap,
                animationSpec = tween(durationMillis = 420),
                label = "video-preview-${video.id}"
            ) { bitmap ->
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

private fun extractPreviewFrames(context: android.content.Context, video: Video): List<Bitmap> {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, video.contentUri)
        val durationUs = (video.durationMs.coerceAtLeast(0L)) * 1_000L
        val timestampsUs = if (durationUs > 8_000_000L) {
            listOf(0.08, 0.30, 0.55, 0.78).map { (durationUs * it).toLong() }
        } else if (durationUs > 2_000_000L) {
            listOf(0.15, 0.55).map { (durationUs * it).toLong() }
        } else {
            listOf(0L)
        }
        timestampsUs.mapNotNull { timeUs ->
            runCatching {
                retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { raw ->
                    scaleDownForPreview(raw)
                }
            }.getOrNull()
        }
    } catch (_: Exception) {
        emptyList()
    } finally {
        runCatching { retriever.release() }
    }
}

private fun scaleDownForPreview(bitmap: Bitmap, maxWidth: Int = 320): Bitmap {
    if (bitmap.width <= maxWidth) return bitmap
    val ratio = maxWidth.toFloat() / bitmap.width.toFloat()
    val targetHeight = (bitmap.height * ratio).toInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(bitmap, maxWidth, targetHeight, true)
    if (scaled !== bitmap) bitmap.recycle()
    return scaled
}
