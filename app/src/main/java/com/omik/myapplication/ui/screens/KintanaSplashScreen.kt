package com.omik.myapplication.ui.screens

import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.omik.myapplication.R
import com.omik.myapplication.data.model.Song
import com.omik.myapplication.ui.selectSplashDiscoveries
import kotlin.math.roundToInt

private val SplashInk = Color(0xFF111B27)
private val SplashTurquoise = Color(0xFF20AFA5)
private val SplashGold = Color(0xFFD5AE43)
private val SplashNight = Color(0xFF07131B)
// A slight rightward crop bias balances the full animated brand bounds in 9:20.
private const val SPLASH_HORIZONTAL_CROP_BIAS = 0.07f
private val SplashCoverAlignment = Alignment { contentSize, containerSize, _ ->
    IntOffset(
        x = ((containerSize.width - contentSize.width) * (SPLASH_HORIZONTAL_CROP_BIAS + 1f) / 2f).roundToInt(),
        y = (containerSize.height - contentSize.height) / 2
    )
}

@Composable
fun KintanaSplashScreen(songs: List<Song>) {
    val discoveries = remember(songs) { selectSplashDiscoveries(songs) }
    val context = LocalContext.current
    var videoFailed by remember { mutableStateOf(false) }
    val splashPlayer = remember(context.applicationContext) {
        ExoPlayer.Builder(context.applicationContext).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
            volume = 0f
            setMediaItem(
                MediaItem.fromUri(
                    Uri.parse("android.resource://${context.packageName}/${R.raw.kintana_splash}")
                )
            )
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(splashPlayer) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { videoFailed = true }
        }
        splashPlayer.addListener(listener)
        if (splashPlayer.playerError != null) videoFailed = true
        onDispose {
            splashPlayer.removeListener(listener)
            splashPlayer.release()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SplashNight)
    ) {
        // First frame of this same video: also the fallback if decoding fails.
        Image(
            painter = painterResource(R.drawable.kintana_splash_poster),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = SplashCoverAlignment,
            modifier = Modifier.fillMaxSize()
        )
        if (!videoFailed) {
            SplashVideoBackground(player = splashPlayer, modifier = Modifier.fillMaxSize())
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            SplashNight.copy(alpha = 0.26f),
                            Color.Transparent,
                            SplashNight.copy(alpha = 0.20f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.weight(1f))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            ) {
                DiscoverStrip(discoveries = discoveries)
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun SplashVideoBackground(player: ExoPlayer, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { viewContext ->
            (LayoutInflater.from(viewContext)
                .inflate(R.layout.kintana_splash_player, null, false) as PlayerView).apply {
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                setResizeMode(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM)
                val contentFrame = findViewById<View>(androidx.media3.ui.R.id.exo_content_frame)
                val alignCoverCrop = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                    alignSplashVideoCrop(this)
                }
                addOnLayoutChangeListener(alignCoverCrop)
                contentFrame?.addOnLayoutChangeListener(alignCoverCrop)
                post { alignSplashVideoCrop(this) }
                this.player = player
            }
        },
        update = { playerView ->
            if (playerView.player !== player) playerView.player = player
            alignSplashVideoCrop(playerView)
        }
    )
}

private fun alignSplashVideoCrop(playerView: PlayerView) {
    val contentFrame = playerView.findViewById<View>(androidx.media3.ui.R.id.exo_content_frame) ?: return
    val horizontalOverflowPx = (contentFrame.width - playerView.width).coerceAtLeast(0)
    contentFrame.translationX = horizontalOverflowPx * (SPLASH_HORIZONTAL_CROP_BIAS / 2f)
}

@Composable
private fun DiscoverStrip(discoveries: List<Song>) {
    val hasDiscoveries = discoveries.isNotEmpty()
    Column(modifier = Modifier.fillMaxWidth()) {
        AnimatedVisibility(
            visible = true,
            enter = fadeIn(tween(durationMillis = 600, delayMillis = 300)) +
                slideInVertically(
                    initialOffsetY = { it / 3 },
                    animationSpec = tween(durationMillis = 600, delayMillis = 300)
                )
        ) {
            Column {
                Text(
                    text = "Discover",
                    color = SplashInk,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val slotCount = if (hasDiscoveries) discoveries.size.coerceAtMost(4) else 4
                    val gap = 10.dp
                    val cardSize = minOf(76.dp, (maxWidth - gap * (slotCount - 1)) / slotCount)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hasDiscoveries) {
                            discoveries.take(4).forEachIndexed { index, song ->
                                key(song.id) {
                                    if (index > 0) Spacer(modifier = Modifier.width(gap))
                                    AnimatedVisibility(
                                        visible = true,
                                        enter = fadeIn(tween(650, delayMillis = 420 + index * 110)) +
                                            slideInVertically(
                                                initialOffsetY = { it / 4 },
                                                animationSpec = tween(650, delayMillis = 420 + index * 110)
                                            )
                                    ) {
                                        LocalAlbumCard(song = song, size = cardSize)
                                    }
                                }
                            }
                        } else {
                            repeat(4) { index ->
                                if (index > 0) Spacer(modifier = Modifier.width(gap))
                                AnimatedVisibility(
                                    visible = true,
                                    enter = fadeIn(tween(650, delayMillis = 420 + index * 110)) +
                                        slideInVertically(
                                            initialOffsetY = { it / 4 },
                                            animationSpec = tween(650, delayMillis = 420 + index * 110)
                                        )
                                ) {
                                    FallbackAlbumCard(index = index, size = cardSize)
                                }
                            }
                        }
                    }
                }
                if (!hasDiscoveries) {
                    Text(
                        text = "Vos pochettes apparaîtront ici",
                        color = SplashInk.copy(alpha = 0.58f),
                        fontSize = 12.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalAlbumCard(song: Song, size: Dp) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(size)
            .shadow(elevation = 5.dp, shape = shape, clip = false)
            .clip(shape)
            .background(Color(0xFF18313C))
            .border(1.dp, Color.White.copy(alpha = 0.72f), shape)
    ) {
        FallbackArtwork(index = (song.id % 4).toInt(), modifier = Modifier.fillMaxSize())
        song.albumArtUri?.let { artworkUri ->
            AsyncImage(
                model = artworkUri,
                contentDescription = "Pochette : ${song.album}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun FallbackAlbumCard(index: Int, size: Dp) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(size)
            .shadow(elevation = 5.dp, shape = shape, clip = false)
            .clip(shape)
            .background(Color(0xFF18313C))
            .border(1.dp, Color.White.copy(alpha = 0.72f), shape)
    ) {
        FallbackArtwork(index = index, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun FallbackArtwork(index: Int, modifier: Modifier = Modifier) {
    val backgrounds = listOf(
        listOf(Color(0xFF153644), Color(0xFF10242E)),
        listOf(Color(0xFF1D4C4A), Color(0xFF142D35)),
        listOf(Color(0xFF283546), Color(0xFF17252E)),
        listOf(Color(0xFF3B3527), Color(0xFF1C2E36))
    )
    Box(
        modifier = modifier.background(Brush.linearGradient(backgrounds[index.mod(4)])),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(SplashTurquoise.copy(alpha = 0.32f), CircleShape)
                .border(1.dp, SplashTurquoise.copy(alpha = 0.82f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .background(SplashInk, CircleShape)
                    .border(1.dp, SplashGold, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "▶",
                    color = SplashGold,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
