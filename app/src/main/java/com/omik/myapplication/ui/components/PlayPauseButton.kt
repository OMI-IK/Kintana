package com.omik.myapplication.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Bouton lecture/pause : retour au toucher et permute l'icône par un fondu. */
@Composable
fun KintanaPlayPauseButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color = Color.Transparent,
    bordure: Dp = 0.dp,
    iconSize: Dp = 36.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    val estAppuye by interactionSource.collectIsPressedAsState()
    val echelle by animateFloatAsState(
        targetValue = if (estAppuye) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 620f),
        label = "lecture-appui"
    )

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(containerColor)
            .border(bordure, borderColor, CircleShape)
            .graphicsLayer {
                scaleX = echelle
                scaleY = echelle
            },
        contentAlignment = Alignment.Center
    ) {
        IconButton(
            onClick = onClick,
            interactionSource = interactionSource,
            modifier = Modifier.fillMaxSize()
        ) {
            AnimatedContent(
                targetState = isPlaying,
                transitionSpec = {
                    fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                },
                label = "lecture-icone"
            ) { enLecture ->
                Icon(
                    imageVector = if (enLecture) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (enLecture) "Pause" else "Lecture",
                    tint = contentColor,
                    modifier = Modifier.size(iconSize)
                )
            }
        }
    }
}
