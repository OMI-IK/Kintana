package com.omik.myapplication.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.omik.myapplication.ui.theme.KintanaNoirFond
import com.omik.myapplication.ui.theme.KintanaNoirSurfaceElevee
import com.omik.myapplication.ui.theme.KintanaOr

/**
 * Geste « tirer vers le bas » façon VLC : l'indicateur KINTANA apparaît au sommet,
 * se cale au seuil puis tourne jusqu'à la fin de l'actualisation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KintanaPullRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val state = rememberPullToRefreshState()
    val rotation by rememberInfiniteTransition(label = "kintana-refresh-spin")
        .animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "kintana-refresh-rotation"
        )
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { if (enabled) onRefresh() },
        modifier = modifier,
        state = state,
        indicator = {
            // Logo d'actualisation qui se cale au seuil, puis tourne pendant le rafraîchissement.
            // Au repos (fraction 0), il est hors écran au-dessus ; il n'apparaît qu'en tirant.
            val fraction = if (isRefreshing) 1f else state.distanceFraction.coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-44).dp * (1f - fraction))
                    .graphicsLayer { alpha = fraction }
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(KintanaNoirFond.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Actualiser",
                    tint = KintanaOr,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = if (isRefreshing) rotation else 0f }
                )
            }
        }
    ) {
        content()
    }
}
