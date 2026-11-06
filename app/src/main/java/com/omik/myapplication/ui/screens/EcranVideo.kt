package com.omik.myapplication.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.omik.myapplication.data.model.Video
import com.omik.myapplication.ui.components.FastScrollLazyColumn as LazyColumn
import com.omik.myapplication.ui.theme.KintanaBlanc
import com.omik.myapplication.ui.theme.KintanaGrisPiste
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaNoirBordure
import com.omik.myapplication.ui.theme.KintanaNoirFond
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaNoirSurfaceElevee
import com.omik.myapplication.ui.theme.KintanaOr
import com.omik.myapplication.ui.theme.KintanaRougeSuppression
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun EcranVideo(
    videos: List<Video>,
    currentVideo: Video?,
    isPlaying: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    errorMessage: String?,
    player: Player?,
    onVideoClick: (Video) -> Unit,
    onPlayPauseClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragPositionRatio by remember { mutableFloatStateOf(0f) }
    var pleinEcran by remember { mutableStateOf(false) }
    var videoInfo by remember { mutableStateOf<Video?>(null) }

    val progressRatio = if (durationMs > 0) {
        if (isDragging) dragPositionRatio else (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(KintanaNoirFond)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = "Ouvrir le profil et le menu latéral",
                    tint = KintanaGrisTexte
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Vidéos",
                    color = KintanaBlanc,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${videos.size} vidéo(s) sur l'appareil",
                    color = KintanaGrisTexte,
                    fontSize = 12.sp
                )
            }
            IconButton(
                onClick = { videoInfo = currentVideo ?: videos.firstOrNull() },
                enabled = videos.isNotEmpty()
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Options de la vidéo",
                    tint = if (videos.isNotEmpty()) KintanaBlanc else KintanaGrisTexte
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(KintanaNoirSurfaceElevee)
        ) {
            if (currentVideo == null) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Videocam,
                        contentDescription = null,
                        tint = KintanaGrisTexte,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Sélectionnez une vidéo ci-dessous pour la lire",
                        color = KintanaGrisTexte,
                        fontSize = 12.sp
                    )
                }
            } else {
                if (!pleinEcran && player != null) {
                    AndroidView(
                        factory = { contexte ->
                            PlayerView(contexte).apply {
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                setShutterBackgroundColor(android.graphics.Color.BLACK)
                                this.player = player
                            }
                        },
                        update = { vue -> vue.player = player },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Surface cliquable transparente pour lire/mettre en pause.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { onPlayPauseClick() }
                )

                if (!isPlaying && errorMessage == null) {
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .background(KintanaNoirSurface.copy(alpha = 0.75f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Lire",
                            tint = KintanaBlanc,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                if (errorMessage != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(KintanaNoirSurface.copy(alpha = 0.92f))
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = KintanaRougeSuppression,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = errorMessage,
                            color = KintanaBlanc,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                IconButton(
                    onClick = { pleinEcran = true },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Fullscreen,
                        contentDescription = "Plein écran",
                        tint = Color.White
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Slider(
            value = progressRatio,
            onValueChange = {
                isDragging = true
                dragPositionRatio = it
            },
            onValueChangeFinished = {
                onSeekTo((dragPositionRatio * durationMs).toLong())
                isDragging = false
            },
            enabled = currentVideo != null && errorMessage == null,
            colors = SliderDefaults.colors(
                thumbColor = KintanaOr,
                activeTrackColor = KintanaOr,
                inactiveTrackColor = KintanaGrisPiste
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDuree(if (isDragging) (dragPositionRatio * durationMs).toLong() else currentPositionMs),
                color = KintanaGrisTexte,
                fontSize = 12.sp
            )
            Text(text = formatDuree(durationMs), color = KintanaGrisTexte, fontSize = 12.sp)
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = currentVideo?.title ?: "Aucune vidéo sélectionnée",
            color = KintanaBlanc,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPreviousClick, enabled = currentVideo != null) {
                Icon(
                    imageVector = Icons.Default.SkipPrevious,
                    contentDescription = "Vidéo précédente",
                    tint = if (currentVideo != null) KintanaBlanc else KintanaGrisTexte,
                    modifier = Modifier.size(32.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(KintanaNoirSurface)
                    .border(2.dp, KintanaOr, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                IconButton(
                    onClick = onPlayPauseClick,
                    enabled = currentVideo != null && errorMessage == null,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Lecture",
                        tint = if (currentVideo != null) KintanaBlanc else KintanaGrisTexte,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            IconButton(onClick = onNextClick, enabled = currentVideo != null) {
                Icon(
                    imageVector = Icons.Default.SkipNext,
                    contentDescription = "Vidéo suivante",
                    tint = if (currentVideo != null) KintanaBlanc else KintanaGrisTexte,
                    modifier = Modifier.size(32.dp)
                )
            }

            IconButton(
                onClick = { if (currentVideo != null) pleinEcran = true },
                enabled = currentVideo != null
            ) {
                Icon(
                    imageVector = Icons.Default.Fullscreen,
                    contentDescription = "Plein écran",
                    tint = if (currentVideo != null) KintanaBlanc else KintanaGrisTexte,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            if (videos.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = null, tint = KintanaGrisTexte, modifier = Modifier.size(42.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Aucune vidéo trouvée", color = KintanaBlanc, fontWeight = FontWeight.Bold)
                        Text(
                            "Ajoutez des vidéos sur l'appareil puis actualisez la bibliothèque.",
                            color = KintanaGrisTexte,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            items(videos, key = { it.id }) { video ->
                val selectionnee = video.id == currentVideo?.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selectionnee) KintanaNoirSurface else Color.Transparent)
                        .clickable { onVideoClick(video) }
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 66.dp, height = 40.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(KintanaNoirSurfaceElevee),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (selectionnee && isPlaying) Icons.Default.PlayArrow else Icons.Default.Videocam,
                            contentDescription = null,
                            tint = if (selectionnee) KintanaOr else KintanaGrisTexte,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = video.title,
                            color = if (selectionnee) KintanaOr else KintanaBlanc,
                            fontSize = 14.sp,
                            fontWeight = if (selectionnee) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${formatDuree(video.durationMs)} · ${formaterFormat(video)}",
                            color = KintanaGrisTexte,
                            fontSize = 11.sp
                        )
                    }

                    IconButton(onClick = { videoInfo = video }) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Informations",
                            tint = KintanaGrisTexte,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(96.dp)) }
        }
    }

    if (pleinEcran && currentVideo != null) {
        Dialog(
            onDismissRequest = { pleinEcran = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                if (player != null) {
                    AndroidView(
                        factory = { contexte ->
                            PlayerView(contexte).apply {
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                setShutterBackgroundColor(android.graphics.Color.BLACK)
                                this.player = player
                            }
                        },
                        update = { vue -> vue.player = player },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { onPlayPauseClick() }
                )
                IconButton(
                    onClick = { pleinEcran = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FullscreenExit,
                        contentDescription = "Quitter le plein écran",
                        tint = Color.White
                    )
                }
                Text(
                    text = currentVideo.title,
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp)
                )
            }
        }
    }

    videoInfo?.let { video ->
        AlertDialog(
            onDismissRequest = { videoInfo = null },
            containerColor = KintanaNoirSurface,
            title = {
                Text("Informations vidéo", color = KintanaOr, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(video.title, color = KintanaBlanc, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Durée : ${formatDuree(video.durationMs)}", color = KintanaGrisTexte, fontSize = 12.sp)
                    Text("Format : ${formaterFormat(video)}", color = KintanaGrisTexte, fontSize = 12.sp)
                    Text(
                        "Fichier : ${video.path.substringAfterLast('/')}",
                        color = KintanaGrisTexte,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Si la vidéo ne démarre pas, son codec n'est peut-être pas pris en charge par l'appareil.",
                        color = KintanaGrisTexte,
                        fontSize = 11.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { videoInfo = null }) {
                    Text("Fermer", color = KintanaOr, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

private fun formaterFormat(video: Video): String {
    val mime = video.mimeType
    if (!mime.isNullOrBlank()) return mime.substringAfter('/').uppercase()
    val extension = video.path.substringAfterLast('.', "")
    return if (extension.isBlank()) "Format inconnu" else extension.uppercase()
}

private fun formatDuree(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}
