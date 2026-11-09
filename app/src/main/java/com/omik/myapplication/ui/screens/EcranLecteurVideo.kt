package com.omik.myapplication.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.omik.myapplication.data.model.Video
import com.omik.myapplication.ui.theme.KintanaBlanc
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaOr
import kotlinx.coroutines.delay
import java.util.Locale

internal const val VIDEO_CONTROLS_AUTO_HIDE_DELAY_MS = 3_000L

internal fun shouldAutoHideVideoControls(isPlaying: Boolean, dialogOpen: Boolean): Boolean =
    isPlaying && !dialogOpen

private data class VideoTrackOption(
    val type: Int,
    val group: Tracks.Group,
    val trackIndex: Int,
    val label: String,
    val selected: Boolean
)

private fun availableTrackOptions(tracks: Tracks): List<VideoTrackOption> =
    tracks.groups.flatMap { group ->
        if (group.type != C.TRACK_TYPE_AUDIO && group.type != C.TRACK_TYPE_TEXT) {
            emptyList()
        } else {
            (0 until group.length).filter(group::isTrackSupported).map { index ->
                val format = group.getTrackFormat(index)
                val language = format.language
                    ?.takeIf { it.isNotBlank() && it != "und" }
                    ?.let { Locale.forLanguageTag(it).getDisplayName(Locale.getDefault()) }
                val fallback = if (group.type == C.TRACK_TYPE_AUDIO) "Audio ${index + 1}" else "Sous-titres ${index + 1}"
                VideoTrackOption(
                    type = group.type,
                    group = group,
                    trackIndex = index,
                    label = format.label?.takeIf { it.isNotBlank() } ?: language ?: fallback,
                    selected = group.isTrackSelected(index)
                )
            }
        }
    }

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
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    onClose: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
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
    var showTracks by remember { mutableStateOf(false) }
    var controlsLocked by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var controlsRevision by remember { mutableIntStateOf(0) }
    var orientation by remember(activity) { mutableIntStateOf(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var availableTracks by remember { mutableStateOf<List<VideoTrackOption>>(emptyList()) }
    var scrubbing by remember { mutableStateOf(false) }
    var seekPreviewFraction by remember { mutableStateOf(0f) }

    fun revealControls() {
        controlsVisible = true
        controlsRevision++
    }

    fun close() {
        playerView?.player = null
        onClose()
    }

    fun selectTrack(option: VideoTrackOption) {
        val activePlayer = player ?: return
        activePlayer.trackSelectionParameters = activePlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(option.type)
            .setTrackTypeDisabled(option.type, false)
            .setOverrideForType(TrackSelectionOverride(option.group.mediaTrackGroup, option.trackIndex))
            .build()
    }

    fun disableSubtitles() {
        val activePlayer = player ?: return
        activePlayer.trackSelectionParameters = activePlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
    }

    BackHandler { close() }

    DisposableEffect(activity) {
        if (activity == null) {
            onDispose { }
        } else {
            val originalOrientation = activity.requestedOrientation
            val insets = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            insets.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insets.hide(WindowInsetsCompat.Type.systemBars())
            onDispose {
                playerView?.player = null
                activity.requestedOrientation = originalOrientation
                insets.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    LaunchedEffect(activity, orientation) {
        activity?.requestedOrientation = orientation
    }

    DisposableEffect(player) {
        if (player == null) {
            availableTracks = emptyList()
            onDispose { }
        } else {
            fun updateTracks(tracks: Tracks) {
                availableTracks = availableTrackOptions(tracks)
            }
            val listener = object : androidx.media3.common.Player.Listener {
                override fun onTracksChanged(tracks: Tracks) = updateTracks(tracks)
            }
            player.addListener(listener)
            updateTracks(player.currentTracks)
            onDispose { player.removeListener(listener) }
        }
    }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) controlsVisible = true
    }

    val dialogOpen = showSettings || showTracks
    LaunchedEffect(controlsRevision, controlsVisible, isPlaying, dialogOpen) {
        if (controlsVisible && shouldAutoHideVideoControls(isPlaying, dialogOpen)) {
            delay(VIDEO_CONTROLS_AUTO_HIDE_DELAY_MS)
            controlsVisible = false
        }
    }

    val audioTracks = availableTracks.filter { it.type == C.TRACK_TYPE_AUDIO }
    val subtitleTracks = availableTracks.filter { it.type == C.TRACK_TYPE_TEXT }
    val displayedFraction = if (scrubbing) seekPreviewFraction else if (durationMs > 0L) {
        (positionMs.toDouble() / durationMs.toDouble()).coerceIn(0.0, 1.0).toFloat()
    } else 0f
    val displayedPositionMs = if (scrubbing && durationMs > 0L) {
        (seekPreviewFraction * durationMs).toLong().coerceIn(0L, durationMs)
    } else positionMs.coerceAtLeast(0L)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (player != null) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    PlayerView(context).apply {
                        useController = false
                        this.resizeMode = resizeMode
                        setShowPreviousButton(false)
                        setShowNextButton(false)
                        this.player = player
                        playerView = this
                    }
                },
                update = { view ->
                    if (view.player !== player) view.player = player
                    view.useController = false
                    view.resizeMode = resizeMode
                    playerView = view
                },
                onRelease = { view -> view.player = null; if (playerView === view) playerView = null }
            )
        }

        Box(
            Modifier.fillMaxSize().pointerInput(Unit) {
                detectTapGestures {
                    controlsVisible = true
                    controlsRevision++
                }
            }
        )

        if (audioOnly) {
            Text("Lecture audio", color = KintanaGrisTexte, modifier = Modifier.align(Alignment.Center))
        }
        error?.let {
            Text(it, color = Color.White, modifier = Modifier.align(Alignment.Center).background(Color.Black.copy(alpha = .7f)).padding(12.dp))
        }

        if (controlsVisible) {
            Row(
                modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = .58f)).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = ::close) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour à la bibliothèque", tint = Color.White)
                }
                Text(
                    video?.title ?: "Chargement…", color = Color.White, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { onPrevious(); revealControls() }, enabled = !controlsLocked) {
                    Icon(Icons.Default.SkipPrevious, "Vidéo précédente", tint = Color.White)
                }
                IconButton(onClick = { onNext(); revealControls() }, enabled = !controlsLocked) {
                    Icon(Icons.Default.SkipNext, "Vidéo suivante", tint = Color.White)
                }
                IconButton(onClick = { showSettings = true; revealControls() }) {
                    Icon(Icons.Default.MoreVert, "Réglages du lecteur", tint = Color.White)
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = .68f)).padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onTogglePlayPause(); revealControls() }, enabled = !controlsLocked) {
                        Icon(
                            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            if (isPlaying) "Mettre en pause" else "Reprendre la lecture",
                            tint = Color.White
                        )
                    }
                    Text(formatVideoTime(displayedPositionMs), color = Color.White)
                    Slider(
                        value = displayedFraction,
                        onValueChange = {
                            scrubbing = true
                            seekPreviewFraction = it
                            revealControls()
                        },
                        onValueChangeFinished = {
                            if (durationMs > 0L && !controlsLocked) {
                                onSeekTo((seekPreviewFraction * durationMs).toLong().coerceIn(0L, durationMs))
                            }
                            scrubbing = false
                            revealControls()
                        },
                        enabled = durationMs > 0L && !controlsLocked,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                    )
                    Text(formatVideoTime(durationMs), color = Color.White)
                }
            }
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
                            TextButton(onClick = { onSetSpeed(speed) }, contentPadding = PaddingValues(2.dp), modifier = Modifier.weight(1f)) {
                                Text("${speed}x", color = if (speed == playbackSpeed) KintanaOr else KintanaBlanc)
                            }
                        }
                    }
                    Text("Orientation", color = KintanaBlanc, fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf(
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE to "Paysage",
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT to "Portrait",
                            ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR to "Auto"
                        ).forEach { (value, label) ->
                            TextButton(onClick = { orientation = value }, contentPadding = PaddingValues(2.dp), modifier = Modifier.weight(1f)) {
                                Text(label, color = if (orientation == value) KintanaOr else KintanaBlanc)
                            }
                        }
                    }
                    Text("Cadrage", color = KintanaBlanc, fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf(
                            AspectRatioFrameLayout.RESIZE_MODE_FIT to "Ajuster",
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "Remplir",
                            AspectRatioFrameLayout.RESIZE_MODE_FILL to "Étirer"
                        ).forEach { (value, label) ->
                            TextButton(onClick = { resizeMode = value }, contentPadding = PaddingValues(2.dp), modifier = Modifier.weight(1f)) {
                                Text(label, color = if (resizeMode == value) KintanaOr else KintanaBlanc)
                            }
                        }
                    }
                    if (audioTracks.isNotEmpty() || subtitleTracks.isNotEmpty()) {
                        TextButton(onClick = { showSettings = false; showTracks = true }) {
                            Text("Pistes audio et sous-titres", color = KintanaBlanc)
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
                    TextButton(onClick = { onStartSleepTimer(15); showSettings = false }) {
                        Text("Minuteur : 15 minutes", color = KintanaBlanc)
                    }
                    TextButton(onClick = { onClearQueue(); showSettings = false }) {
                        Text("Vider la file vidéo", color = KintanaBlanc)
                    }
                    TextButton(onClick = { showSettings = false; onEnterPictureInPicture() }) {
                        Text("Image dans l’image", color = KintanaBlanc)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettings = false }) { Text("Fermer", color = KintanaOr) }
            }
        )
    }

    if (showTracks) {
        AlertDialog(
            onDismissRequest = { showTracks = false },
            containerColor = KintanaNoirSurface,
            title = { Text("Pistes disponibles", color = KintanaOr, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (audioTracks.isNotEmpty()) {
                        Text("Audio", color = KintanaBlanc, fontWeight = FontWeight.Medium)
                        audioTracks.forEach { option ->
                            TextButton(onClick = { selectTrack(option); showTracks = false }) {
                                Text("${if (option.selected) "✓ " else ""}${option.label}", color = KintanaBlanc)
                            }
                        }
                    }
                    if (subtitleTracks.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Sous-titres", color = KintanaBlanc, fontWeight = FontWeight.Medium)
                        TextButton(onClick = { disableSubtitles(); showTracks = false }) {
                            Text("Désactivés", color = if (subtitleTracks.none { it.selected }) KintanaOr else KintanaBlanc)
                        }
                        subtitleTracks.forEach { option ->
                            TextButton(onClick = { selectTrack(option); showTracks = false }) {
                                Text("${if (option.selected) "✓ " else ""}${option.label}", color = KintanaBlanc)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTracks = false }) { Text("Fermer", color = KintanaOr) }
            }
        )
    }
}

private fun formatVideoTime(timeMs: Long): String {
    val totalSeconds = (timeMs.coerceAtLeast(0L) / 1_000L)
    val seconds = totalSeconds % 60
    val minutes = (totalSeconds / 60) % 60
    val hours = totalSeconds / 3_600
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%d:%02d".format(totalSeconds / 60, seconds)
}
