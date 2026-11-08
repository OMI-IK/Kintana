package com.omik.myapplication.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.omik.myapplication.data.model.Video
import com.omik.myapplication.ui.theme.KintanaBlanc
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaOr

/** The service owns the player. This view only attaches/detaches its surface. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun EcranLecteurVideo(
    video: Video?,
    player: ExoPlayer?,
    error: String?,
    audioOnly: Boolean,
    repeat: Boolean,
    playbackSpeed: Float,
    onClose: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSetRepeat: (Boolean) -> Unit,
    onSetAudioOnly: (Boolean) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onStartSleepTimer: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onEnterPictureInPicture: () -> Unit
) {
    val activity = LocalContext.current as? Activity
    var playerView by remember { mutableStateOf<PlayerView?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var controlsLocked by remember { mutableStateOf(false) }

    fun close() {
        playerView?.player = null
        onClose()
    }
    BackHandler { close() }

    DisposableEffect(activity) {
        if (activity == null) return@DisposableEffect onDispose { }
        val originalOrientation = activity.requestedOrientation
        val insets = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        insets.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        insets.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            playerView?.player = null
            activity.requestedOrientation = originalOrientation
            insets.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (player != null) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    PlayerView(context).apply {
                        useController = !controlsLocked
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShowPreviousButton(false)
                        setShowNextButton(false)
                        this.player = player
                        playerView = this
                    }
                },
                update = { view ->
                    if (view.player !== player) view.player = player
                    view.useController = !controlsLocked
                    playerView = view
                },
                onRelease = { view -> view.player = null; if (playerView === view) playerView = null }
            )
        }
        if (audioOnly) {
            Text("Lecture audio", color = KintanaGrisTexte, modifier = Modifier.align(Alignment.Center))
        }
        error?.let { Text(it, color = Color.White, modifier = Modifier.align(Alignment.Center).background(Color.Black.copy(alpha = .7f)).padding(12.dp)) }
        Row(
            modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter).background(Color.Black.copy(alpha = .55f)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = ::close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour à la bibliothèque", tint = Color.White) }
            Text(video?.title ?: "Chargement…", color = Color.White, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            IconButton(onClick = onPrevious, enabled = !controlsLocked) { Icon(Icons.Default.SkipPrevious, "Vidéo précédente", tint = Color.White) }
            IconButton(onClick = onNext, enabled = !controlsLocked) { Icon(Icons.Default.SkipNext, "Vidéo suivante", tint = Color.White) }
            IconButton(onClick = { showSettings = true }) { Icon(Icons.Default.MoreVert, "Réglages du lecteur", tint = Color.White) }
        }
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = KintanaNoirSurface,
            title = { Text("Réglages vidéo", color = KintanaOr, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Vitesse : ${playbackSpeed}x", color = KintanaBlanc)
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { speed ->
                            TextButton(onClick = { onSetSpeed(speed) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(2.dp), modifier = Modifier.weight(1f)) {
                                Text("${speed}x", color = if (speed == playbackSpeed) KintanaOr else KintanaBlanc)
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = repeat, onCheckedChange = onSetRepeat)
                        Text("Répéter la vidéo", color = KintanaBlanc)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = audioOnly, onCheckedChange = onSetAudioOnly)
                        Text("Lecture audio seule", color = KintanaBlanc)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = controlsLocked, onCheckedChange = { controlsLocked = it })
                        Text("Verrouiller les commandes", color = KintanaBlanc)
                    }
                    TextButton(onClick = { onStartSleepTimer(15); showSettings = false }) { Text("Minuteur : 15 minutes", color = KintanaBlanc) }
                    TextButton(onClick = { onClearQueue(); showSettings = false }) { Text("Vider la file vidéo", color = KintanaBlanc) }
                    TextButton(onClick = { showSettings = false; onEnterPictureInPicture() }) { Text("Image dans l’image", color = KintanaBlanc) }
                }
            },
            confirmButton = { TextButton(onClick = { showSettings = false }) { Text("Fermer", color = KintanaOr) } }
        )
    }
}
